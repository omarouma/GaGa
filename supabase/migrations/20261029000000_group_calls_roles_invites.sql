-- =============================================================================
-- Group calling, group role management and invite links.
-- =============================================================================
-- GaGa groups were chat-only: `gaga_create_call` accepts a single `callee_id`
-- and every call surface is 1:1. LiveKit itself is a multi-party SFU and the
-- `livekit-token` Edge Function already authorises any member listed in
-- `call_history.participant_ids`, so the missing pieces are purely:
--
--   1. a way to create a call row whose participants are the whole group,
--   2. admin/owner role management (promote / demote / transfer ownership),
--   3. shareable invite links so people can join a group without being added
--      one-by-one by an admin.
--
-- Everything here is idempotent (`create or replace`, `if not exists`) so it can
-- be applied to the already-provisioned live project safely.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. gaga_create_group_call: create one multi-party call for a group chat.
--    * Caller must be a member of the group.
--    * Participants are taken from `group_members` (authoritative), never from
--      the client, so a caller cannot ring arbitrary users.
--    * Only the caller's own busy state is checked: a group call must not be
--      blocked because one member happens to be on a 1:1 call.
--    * Replays an existing request id instead of creating a duplicate ring.
-- -----------------------------------------------------------------------------
create or replace function public.gaga_create_group_call(
  p_chat_id text, p_type text, p_caller_id uuid, p_request_id uuid default null
) returns jsonb language plpgsql security invoker set search_path = '' as $$
declare
  v_chat public.chats%rowtype;
  v_existing public.call_history%rowtype;
  v_id uuid := coalesce(p_request_id, gen_random_uuid());
  v_room text;
  v_now timestamptz := now();
  v_members text[];
begin
  if p_caller_id is null or p_type is null or p_type not in ('voice','video')
     or nullif(btrim(p_chat_id),'') is null then
    return jsonb_build_object('error','INVALID_CALL_REQUEST');
  end if;

  select * into v_chat from public.chats where id = p_chat_id;
  if not found then return jsonb_build_object('error','CHAT_NOT_FOUND'); end if;
  if not (p_caller_id::text = any(coalesce(v_chat.participants,'{}'::text[]))) then
    return jsonb_build_object('error','NOT_CHAT_MEMBERS');
  end if;

  -- Authoritative membership list.
  select coalesce(array_agg(distinct gm.user_id::text), '{}'::text[]) into v_members
    from public.group_members gm where gm.group_id::text = p_chat_id;
  if coalesce(array_length(v_members,1),0) < 2 then
    v_members := coalesce(v_chat.participants,'{}'::text[]);
  end if;
  if coalesce(array_length(v_members,1),0) < 2 then
    return jsonb_build_object('error','GROUP_TOO_SMALL');
  end if;
  -- The caller is always a participant even if the membership row is stale.
  if not (p_caller_id::text = any(v_members)) then
    v_members := array_prepend(p_caller_id::text, v_members);
  end if;

  -- Idempotent replay.
  select * into v_existing from public.call_history where id = v_id;
  if found then
    if v_existing.caller_id <> p_caller_id or v_existing.chat_id is distinct from p_chat_id
       or v_existing.type <> p_type then
      return jsonb_build_object('error','INVALID_REQUEST_ID');
    end if;
    if v_existing.ended_at is not null
       or v_existing.status not in ('calling','ringing','connecting','connected','accepted','reconnecting') then
      return jsonb_build_object('error','CALL_ALREADY_FINISHED');
    end if;
    return jsonb_build_object('call_id',v_existing.id,'room_id',v_existing.room_id,
      'status',v_existing.status,'caller_id',p_caller_id,'callee_id',null,
      'call_type',p_type,'participants',v_existing.participant_ids,'replayed',true);
  end if;

  -- Only the caller's own active call blocks a new group call.
  if exists(select 1 from public.call_history h where h.ended_at is null
    and (h.caller_id = p_caller_id or h.callee_id = p_caller_id)
    and (
      (h.status in ('calling','ringing','connecting') and coalesce(h.started_at,h.created_at) > v_now - interval '2 minutes') or
      (h.status in ('connected','reconnecting','accepted') and
        ((h.last_heartbeat_at is not null and h.last_heartbeat_at > v_now - interval '2 minutes') or
         (h.last_heartbeat_at is null and coalesce(h.started_at,h.created_at) > v_now - interval '12 hours')))
    )) then
    return jsonb_build_object('error','BUSY','message','BUSY');
  end if;

  v_room := 'gaga_call_' || replace(v_id::text,'-','');
  insert into public.call_history(id,chat_id,caller_id,callee_id,type,status,participant_ids,room_id,started_at)
    values(v_id,p_chat_id,p_caller_id,null,p_type,'ringing',v_members,v_room,v_now);
  insert into public.call_signaling(call_id,caller_id,callee_id,caller_ice,callee_ice,room_id)
    values(v_id,p_caller_id,null,'[]'::jsonb,'[]'::jsonb,v_room);

  return jsonb_build_object('call_id',v_id,'room_id',v_room,'status','ringing',
    'caller_id',p_caller_id,'callee_id',null,'call_type',p_type,
    'participants',v_members,'replayed',false);
end $$;
revoke all on function public.gaga_create_group_call(text,text,uuid,uuid) from public,anon,authenticated;
grant execute on function public.gaga_create_group_call(text,text,uuid,uuid) to service_role;

-- -----------------------------------------------------------------------------
-- 2. Role management. `group_members.role` is the source of truth for the
--    client; `groups.admins` is the legacy mirror used by older RPCs, so both
--    are kept in sync.
-- -----------------------------------------------------------------------------
create or replace function public.gaga_group_set_role(
  p_group_id uuid, p_user_id uuid, p_role text
) returns void language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); v_role text := lower(coalesce(p_role,''));
begin
  if v_uid is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode='42501';
  end if;
  if v_role not in ('admin','member') then
    raise exception 'Invalid role' using errcode='22023';
  end if;
  if p_user_id = v_uid then
    raise exception 'You cannot change your own role' using errcode='22023';
  end if;
  -- Only the owner (or an existing admin) may change roles, and an admin may
  -- not modify the owner.
  if not exists(
    select 1 from public.group_members me
    where me.group_id = p_group_id and me.user_id = v_uid and me.role in ('owner','admin')
  ) then
    raise exception 'Not authorized' using errcode='42501';
  end if;
  if exists(
    select 1 from public.group_members tgt
    where tgt.group_id = p_group_id and tgt.user_id = p_user_id and tgt.role = 'owner'
  ) then
    raise exception 'Cannot change the owner role' using errcode='42501';
  end if;
  if not exists(select 1 from public.group_members tgt
                where tgt.group_id = p_group_id and tgt.user_id = p_user_id) then
    raise exception 'Not a member' using errcode='22023';
  end if;

  update public.group_members set role = v_role
    where group_id = p_group_id and user_id = p_user_id;

  -- Keep the legacy `groups.admins` text[] mirror consistent.
  update public.groups g set
    admins = case when v_role = 'admin'
      then (select coalesce(array_agg(distinct a),'{}'::text[]) from unnest(coalesce(g.admins,'{}'::text[]) || p_user_id::text) a)
      else (select coalesce(array_agg(a),'{}'::text[]) from unnest(coalesce(g.admins,'{}'::text[])) a where a <> p_user_id::text)
    end,
    updated_at = timezone('utc', now())
  where g.id = p_group_id;
end $$;
revoke all on function public.gaga_group_set_role(uuid,uuid,text) from public,anon;
grant execute on function public.gaga_group_set_role(uuid,uuid,text) to authenticated;

create or replace function public.gaga_group_transfer_ownership(
  p_group_id uuid, p_new_owner uuid
) returns void language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); v_old uuid;
begin
  if v_uid is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode='42501';
  end if;
  if p_new_owner is null or p_new_owner = v_uid then
    raise exception 'Invalid new owner' using errcode='22023';
  end if;
  select user_id into v_old from public.group_members
    where group_id = p_group_id and role = 'owner';
  if v_old is null or v_old <> v_uid then
    raise exception 'Only the owner can transfer ownership' using errcode='42501';
  end if;
  if not exists(select 1 from public.group_members
                where group_id = p_group_id and user_id = p_new_owner) then
    raise exception 'Not a member' using errcode='22023';
  end if;

  update public.group_members set role = 'owner'
    where group_id = p_group_id and user_id = p_new_owner;
  update public.group_members set role = 'admin'
    where group_id = p_group_id and user_id = v_uid;

  update public.groups g set
    created_by = p_new_owner,
    admins = (select coalesce(array_agg(distinct a),'{}'::text[])
              from unnest(coalesce(g.admins,'{}'::text[]) || v_uid::text) a),
    updated_at = timezone('utc', now())
  where g.id = p_group_id;
end $$;
revoke all on function public.gaga_group_transfer_ownership(uuid,uuid) from public,anon;
grant execute on function public.gaga_group_transfer_ownership(uuid,uuid) to authenticated;

-- -----------------------------------------------------------------------------
-- 3. Invite links. A code is a short random token; joining is idempotent.
-- -----------------------------------------------------------------------------
create table if not exists public.group_invites (
  code        text primary key,
  group_id    uuid not null references public.groups(id) on delete cascade,
  created_by  uuid not null,
  created_at  timestamptz not null default timezone('utc', now()),
  expires_at  timestamptz,
  revoked_at  timestamptz,
  max_uses    integer,
  uses        integer not null default 0
);
create index if not exists group_invites_group_idx on public.group_invites(group_id);

alter table public.group_invites enable row level security;

drop policy if exists group_invites_admin_read on public.group_invites;
create policy group_invites_admin_read on public.group_invites
  for select using (
    exists(select 1 from public.group_members m
           where m.group_id = group_invites.group_id
             and m.user_id = auth.uid() and m.role in ('owner','admin'))
  );
-- No direct insert/update/delete policies: all writes go through the
-- SECURITY DEFINER RPCs below, which enforce admin/owner checks.

create or replace function public.gaga_group_create_invite(
  p_group_id uuid, p_ttl_hours integer default 168, p_max_uses integer default null
) returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); v_code text;
begin
  if v_uid is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode='42501';
  end if;
  if not exists(select 1 from public.group_members m
                where m.group_id = p_group_id and m.user_id = v_uid
                  and m.role in ('owner','admin')) then
    raise exception 'Not authorized' using errcode='42501';
  end if;
  v_code := upper(substr(replace(gen_random_uuid()::text,'-',''), 1, 10));
  insert into public.group_invites(code, group_id, created_by, expires_at, max_uses)
    values (v_code, p_group_id, v_uid,
            case when coalesce(p_ttl_hours,0) > 0
                 then timezone('utc', now()) + make_interval(hours => p_ttl_hours)
                 else null end,
            p_max_uses);
  return jsonb_build_object('code', v_code, 'group_id', p_group_id);
end $$;
revoke all on function public.gaga_group_create_invite(uuid,integer,integer) from public,anon;
grant execute on function public.gaga_group_create_invite(uuid,integer,integer) to authenticated;

create or replace function public.gaga_group_join_invite(p_code text)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid(); v_inv public.group_invites%rowtype;
begin
  if v_uid is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode='42501';
  end if;
  select * into v_inv from public.group_invites
    where code = upper(btrim(coalesce(p_code,''))) for update;
  if not found then return jsonb_build_object('error','INVITE_NOT_FOUND'); end if;
  if v_inv.revoked_at is not null then return jsonb_build_object('error','INVITE_REVOKED'); end if;
  if v_inv.expires_at is not null and v_inv.expires_at < timezone('utc', now()) then
    return jsonb_build_object('error','INVITE_EXPIRED');
  end if;
  if v_inv.max_uses is not null and v_inv.uses >= v_inv.max_uses then
    return jsonb_build_object('error','INVITE_EXHAUSTED');
  end if;

  if not exists(select 1 from public.group_members
                where group_id = v_inv.group_id and user_id = v_uid) then
    insert into public.group_members(group_id, user_id, role)
      values (v_inv.group_id, v_uid, 'member');
    update public.groups g set
      participants = (select coalesce(array_agg(distinct p),'{}'::text[])
                      from unnest(coalesce(g.participants,'{}'::text[]) || v_uid::text) p),
      updated_at = timezone('utc', now())
    where g.id = v_inv.group_id;
    update public.chats c set
      participants = (select coalesce(array_agg(distinct p),'{}'::text[])
                      from unnest(coalesce(c.participants,'{}'::text[]) || v_uid::text) p),
      updated_at = timezone('utc', now())
    where c.id = v_inv.group_id::text;
    update public.group_invites set uses = uses + 1 where code = v_inv.code;
  end if;

  return jsonb_build_object('group_id', v_inv.group_id, 'joined', true);
end $$;
revoke all on function public.gaga_group_join_invite(text) from public,anon;
grant execute on function public.gaga_group_join_invite(text) to authenticated;

create or replace function public.gaga_group_revoke_invite(p_code text)
returns void language plpgsql security definer set search_path = '' as $$
declare v_uid uuid := auth.uid();
begin
  if v_uid is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode='42501';
  end if;
  update public.group_invites i set revoked_at = timezone('utc', now())
    where i.code = upper(btrim(coalesce(p_code,'')))
      and exists(select 1 from public.group_members m
                 where m.group_id = i.group_id and m.user_id = v_uid
                   and m.role in ('owner','admin'));
  if not found then raise exception 'Not authorized' using errcode='42501'; end if;
end $$;
revoke all on function public.gaga_group_revoke_invite(text) from public,anon;
grant execute on function public.gaga_group_revoke_invite(text) to authenticated;
