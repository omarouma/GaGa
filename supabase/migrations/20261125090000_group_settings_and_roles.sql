-- GaGa Groups: settings, privacy and role management (Group Spec §4, §5, §12)
--
-- Adds one authoritative settings row per group plus the security-definer RPCs
-- the Android client uses to read and mutate it. Everything is additive and
-- idempotent so it can be applied to the live project without a data migration.
--
-- Design notes
--  * `public.groups` stays the source of truth for identity (name/avatar/circle).
--    This table only holds behaviour/permission configuration.
--  * Direct table writes are not granted to clients: every mutation goes through
--    `gaga_group_settings_upsert`, which re-checks that the caller is an
--    owner/admin. That keeps the permission model in one place.
--  * `gaga_group_settings_get` returns a fully-populated object even when no row
--    exists yet, so the client never has to special-case "settings not created".

create table if not exists public.group_settings (
  group_id uuid primary key references public.groups(id) on delete cascade,
  privacy text not null default 'private',
  join_approval boolean not null default true,
  who_can_send text not null default 'everyone',
  who_can_add_members text not null default 'admins',
  who_can_edit_info text not null default 'admins',
  who_can_start_calls text not null default 'everyone',
  member_visibility text not null default 'members',
  announcement_only boolean not null default false,
  welcome_message text,
  rules text,
  tags text[] not null default '{}'::text[],
  disappearing_seconds integer not null default 0,
  invite_slug text,
  invite_expires_at timestamptz,
  invite_revoked boolean not null default false,
  updated_at timestamptz not null default timezone('utc', now()),
  updated_by uuid
);

do $$ begin
  if not exists (select 1 from pg_constraint where conname = 'group_settings_privacy_check') then
    alter table public.group_settings add constraint group_settings_privacy_check
      check (privacy in ('private','invite_only','public'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'group_settings_who_send_check') then
    alter table public.group_settings add constraint group_settings_who_send_check
      check (who_can_send in ('everyone','admins'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'group_settings_who_add_check') then
    alter table public.group_settings add constraint group_settings_who_add_check
      check (who_can_add_members in ('everyone','admins'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'group_settings_who_edit_check') then
    alter table public.group_settings add constraint group_settings_who_edit_check
      check (who_can_edit_info in ('everyone','admins'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'group_settings_who_call_check') then
    alter table public.group_settings add constraint group_settings_who_call_check
      check (who_can_start_calls in ('everyone','admins'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'group_settings_visibility_check') then
    alter table public.group_settings add constraint group_settings_visibility_check
      check (member_visibility in ('members','admins'));
  end if;
  if not exists (select 1 from pg_constraint where conname = 'group_settings_disappearing_check') then
    alter table public.group_settings add constraint group_settings_disappearing_check
      check (disappearing_seconds >= 0 and disappearing_seconds <= 7776000);
  end if;
end $$;

create index if not exists group_settings_invite_slug_idx
  on public.group_settings (invite_slug) where invite_slug is not null;

alter table public.group_settings enable row level security;

drop policy if exists group_settings_read_members on public.group_settings;
create policy group_settings_read_members on public.group_settings
  for select to authenticated
  using (
    exists (
      select 1 from public.group_members gm
      where gm.group_id = group_settings.group_id and gm.user_id = auth.uid()
    )
  );

-- No insert/update/delete policies: writes only through the RPC below.

-- Backfill: every existing group gets a default row so joins/reads are uniform.
insert into public.group_settings (group_id)
select g.id from public.groups g
on conflict (group_id) do nothing;

-- ---------------------------------------------------------------------------
-- Read
-- ---------------------------------------------------------------------------
create or replace function public.gaga_group_settings_get(p_group_id uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_row public.group_settings;
begin
  if auth.uid() is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode = '42501';
  end if;
  if not exists (
    select 1 from public.group_members gm
    where gm.group_id = p_group_id and gm.user_id = auth.uid()
  ) then
    raise exception 'Not a member' using errcode = '42501';
  end if;

  insert into public.group_settings (group_id) values (p_group_id)
  on conflict (group_id) do nothing;

  select * into v_row from public.group_settings where group_id = p_group_id;

  return jsonb_build_object(
    'group_id', v_row.group_id,
    'privacy', v_row.privacy,
    'join_approval', v_row.join_approval,
    'who_can_send', v_row.who_can_send,
    'who_can_add_members', v_row.who_can_add_members,
    'who_can_edit_info', v_row.who_can_edit_info,
    'who_can_start_calls', v_row.who_can_start_calls,
    'member_visibility', v_row.member_visibility,
    'announcement_only', v_row.announcement_only,
    'welcome_message', v_row.welcome_message,
    'rules', v_row.rules,
    'tags', to_jsonb(v_row.tags),
    'disappearing_seconds', v_row.disappearing_seconds,
    'invite_slug', v_row.invite_slug,
    'invite_expires_at', v_row.invite_expires_at,
    'invite_revoked', v_row.invite_revoked,
    'updated_at', v_row.updated_at
  );
end $$;

-- ---------------------------------------------------------------------------
-- Upsert (owner/admin only). Only whitelisted keys are honoured.
-- ---------------------------------------------------------------------------
create or replace function public.gaga_group_settings_upsert(p_group_id uuid, p_settings jsonb)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  v_privacy text;
  v_send text;
  v_add text;
  v_edit text;
  v_call text;
  v_visibility text;
  v_disappearing integer;
  v_row public.group_settings;
begin
  if auth.uid() is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode = '42501';
  end if;
  if not exists (
    select 1 from public.groups g
    where g.id = p_group_id
      and (g.created_by = auth.uid() or auth.uid()::text = any(coalesce(g.admins, '{}'::text[])))
  ) then
    raise exception 'Not authorized' using errcode = '42501';
  end if;

  v_privacy := case when p_settings ? 'privacy' and p_settings->>'privacy' in ('private','invite_only','public')
                    then p_settings->>'privacy' end;
  v_send := case when p_settings ? 'who_can_send' and p_settings->>'who_can_send' in ('everyone','admins')
                 then p_settings->>'who_can_send' end;
  v_add := case when p_settings ? 'who_can_add_members' and p_settings->>'who_can_add_members' in ('everyone','admins')
                then p_settings->>'who_can_add_members' end;
  v_edit := case when p_settings ? 'who_can_edit_info' and p_settings->>'who_can_edit_info' in ('everyone','admins')
                 then p_settings->>'who_can_edit_info' end;
  v_call := case when p_settings ? 'who_can_start_calls' and p_settings->>'who_can_start_calls' in ('everyone','admins')
                 then p_settings->>'who_can_start_calls' end;
  v_visibility := case when p_settings ? 'member_visibility' and p_settings->>'member_visibility' in ('members','admins')
                       then p_settings->>'member_visibility' end;
  v_disappearing := case when p_settings ? 'disappearing_seconds'
                              and (p_settings->>'disappearing_seconds') ~ '^[0-9]+$'
                              and (p_settings->>'disappearing_seconds')::int between 0 and 7776000
                         then (p_settings->>'disappearing_seconds')::int end;

  insert into public.group_settings (group_id) values (p_group_id)
  on conflict (group_id) do nothing;

  update public.group_settings s set
    privacy = coalesce(v_privacy, s.privacy),
    join_approval = coalesce((p_settings->>'join_approval')::boolean, s.join_approval),
    who_can_send = coalesce(v_send, s.who_can_send),
    who_can_add_members = coalesce(v_add, s.who_can_add_members),
    who_can_edit_info = coalesce(v_edit, s.who_can_edit_info),
    who_can_start_calls = coalesce(v_call, s.who_can_start_calls),
    member_visibility = coalesce(v_visibility, s.member_visibility),
    announcement_only = coalesce((p_settings->>'announcement_only')::boolean, s.announcement_only),
    welcome_message = case when p_settings ? 'welcome_message'
                           then nullif(btrim(coalesce(p_settings->>'welcome_message','')), '') else s.welcome_message end,
    rules = case when p_settings ? 'rules'
                 then nullif(btrim(coalesce(p_settings->>'rules','')), '') else s.rules end,
    tags = case when p_settings ? 'tags' and jsonb_typeof(p_settings->'tags') = 'array'
                then array(select left(btrim(value), 32) from jsonb_array_elements_text(p_settings->'tags') as value
                           where btrim(value) <> '' limit 12)
                else s.tags end,
    disappearing_seconds = coalesce(v_disappearing, s.disappearing_seconds),
    invite_slug = case when p_settings ? 'rotate_invite' and (p_settings->>'rotate_invite')::boolean
                       then encode(gen_random_bytes(9), 'hex') else s.invite_slug end,
    invite_revoked = case when p_settings ? 'revoke_invite' and (p_settings->>'revoke_invite')::boolean
                          then true
                          when p_settings ? 'rotate_invite' and (p_settings->>'rotate_invite')::boolean
                          then false
                          else s.invite_revoked end,
    invite_expires_at = case when p_settings ? 'invite_expires_in_days'
                             then timezone('utc', now()) + make_interval(days => (p_settings->>'invite_expires_in_days')::int)
                             else s.invite_expires_at end,
    updated_at = timezone('utc', now()),
    updated_by = auth.uid()
  where s.group_id = p_group_id;

  select * into v_row from public.group_settings where group_id = p_group_id;

  return jsonb_build_object(
    'group_id', v_row.group_id,
    'privacy', v_row.privacy,
    'join_approval', v_row.join_approval,
    'who_can_send', v_row.who_can_send,
    'who_can_add_members', v_row.who_can_add_members,
    'who_can_edit_info', v_row.who_can_edit_info,
    'who_can_start_calls', v_row.who_can_start_calls,
    'member_visibility', v_row.member_visibility,
    'announcement_only', v_row.announcement_only,
    'welcome_message', v_row.welcome_message,
    'rules', v_row.rules,
    'tags', to_jsonb(v_row.tags),
    'disappearing_seconds', v_row.disappearing_seconds,
    'invite_slug', v_row.invite_slug,
    'invite_expires_at', v_row.invite_expires_at,
    'invite_revoked', v_row.invite_revoked,
    'updated_at', v_row.updated_at
  );
end $$;

-- ---------------------------------------------------------------------------
-- Role management: owner promotes/demotes admins (Group Spec §4)
-- ---------------------------------------------------------------------------
create or replace function public.gaga_group_set_role(p_group_id uuid, p_user_id uuid, p_role text)
returns void language plpgsql security definer set search_path = '' as $$
declare v_owner uuid;
begin
  if auth.uid() is null or not gaga_private.session_active() then
    raise exception 'Sign in required' using errcode = '42501';
  end if;
  if p_role not in ('admin','member') then
    raise exception 'Invalid role' using errcode = '22023';
  end if;
  select g.created_by into v_owner from public.groups g where g.id = p_group_id;
  if v_owner is null then
    raise exception 'Group unavailable' using errcode = '42501';
  end if;
  if auth.uid() <> v_owner then
    raise exception 'Only the owner can change roles' using errcode = '42501';
  end if;
  if p_user_id = v_owner then
    raise exception 'Owner role cannot be changed' using errcode = '22023';
  end if;

  update public.group_members gm set role = p_role
  where gm.group_id = p_group_id and gm.user_id = p_user_id;

  update public.groups g set
    admins = case when p_role = 'admin'
                  then (select array_agg(distinct x) from unnest(coalesce(g.admins, '{}'::text[]) || p_user_id::text) x)
                  else array_remove(coalesce(g.admins, '{}'::text[]), p_user_id::text) end,
    updated_at = timezone('utc', now())
  where g.id = p_group_id;

  perform set_config('gaga.trusted_rpc', 'on', true);
  update public.chats c set
    admins = case when p_role = 'admin'
                  then (select array_agg(distinct x) from unnest(coalesce(c.admins, '{}'::text[]) || p_user_id::text) x)
                  else array_remove(coalesce(c.admins, '{}'::text[]), p_user_id::text) end,
    updated_at = timezone('utc', now())
  where c.id = p_group_id::text;
end $$;

revoke all on function public.gaga_group_settings_get(uuid) from public, anon;
revoke all on function public.gaga_group_settings_upsert(uuid, jsonb) from public, anon;
revoke all on function public.gaga_group_set_role(uuid, uuid, text) from public, anon;
grant execute on function public.gaga_group_settings_get(uuid) to authenticated;
grant execute on function public.gaga_group_settings_upsert(uuid, jsonb) to authenticated;
grant execute on function public.gaga_group_set_role(uuid, uuid, text) to authenticated;
