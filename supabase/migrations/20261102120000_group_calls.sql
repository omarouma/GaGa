-- =============================================================================
-- Group calls: create a call that rings every member of a group chat.
-- =============================================================================
-- The call stack was 1:1 only: `gaga_create_call` takes a single `p_callee_id`
-- and `call_history.callee_id` is a single uuid. The rest of the pipeline was
-- already multi-party capable, which is why this migration only has to fill the
-- one missing gap:
--
--   * `call_history.participant_ids text[]` already exists (20260820000300).
--   * `livekit-token` already authorises any id listed in `participant_ids`
--     (`isParticipant`), so every member can mint a room token.
--   * `LiveKitCallManager` already renders `room.remoteParticipants`.
--
-- What was missing was a way to *create* such a call and to let a non-caller
-- participant end it. `gaga_touch_call` and `gaga_finish_call` only matched
-- `caller_id`/`callee_id`, so a group member could join but never leave or end.
--
-- Design notes
-- ------------
--   * A group call is a normal `call_history` row: `callee_id` is NULL and
--     `participant_ids` holds caller + every other chat member. Keeping one row
--     type means history, the call-event chat item and RLS all keep working.
--   * Membership is read from `chats.participants` at creation time, so a member
--     added later does not retroactively join a call already in progress.
--   * Blocked users are filtered out of the ring list rather than failing the
--     whole call: a group call should not be impossible because one member
--     blocked the caller.
--   * Idempotent: re-using `p_request_id` replays the existing row.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- gaga_create_group_call: atomic, idempotent group call creation.
-- Returns {call_id, room_id, status, caller_id, call_type, participant_ids,
-- replayed} on success, or {error, message?} on failure.
-- -----------------------------------------------------------------------------
create or replace function public.gaga_create_group_call(
  p_chat_id text,
  p_type text,
  p_caller_id uuid,
  p_request_id uuid default null
) returns jsonb language plpgsql security invoker set search_path = '' as $$
declare
  v_chat public.chats%rowtype;
  v_existing public.call_history%rowtype;
  v_id uuid := coalesce(p_request_id, gen_random_uuid());
  v_room text;
  v_now timestamptz := now();
  v_members text[];
  v_ring text[];
begin
  if p_caller_id is null or p_type is null or p_type not in ('voice','video')
     or nullif(btrim(p_chat_id),'') is null then
    return jsonb_build_object('error','INVALID_CALL_REQUEST');
  end if;

  select * into v_chat from public.chats where id = p_chat_id;
  if not found then return jsonb_build_object('error','CHAT_NOT_FOUND'); end if;

  v_members := coalesce(v_chat.participants,'{}'::text[]);
  if not (p_caller_id::text = any(v_members)) then
    return jsonb_build_object('error','NOT_CHAT_MEMBERS');
  end if;

  -- A group call needs at least one other member besides the caller.
  if coalesce(array_length(v_members,1),0) < 2 then
    return jsonb_build_object('error','NOT_A_GROUP');
  end if;

  -- Everyone except the caller who has not blocked the caller (or been blocked
  -- by them). Filtering rather than failing keeps one bad relationship from
  -- making the group uncallable.
  select coalesce(array_agg(m order by m),'{}'::text[]) into v_ring
  from unnest(v_members) as m
  where m <> p_caller_id::text
    and exists (select 1 from public.users u where u.id::text = m)
    and not exists (
      select 1 from public.blocked_users b
      where (b.blocker_id = p_caller_id and b.blocked_id::text = m)
         or (b.blocker_id::text = m and b.blocked_id = p_caller_id)
    );

  if coalesce(array_length(v_ring,1),0) = 0 then
    return jsonb_build_object('error','NO_CALLABLE_MEMBERS');
  end if;

  -- Replay an existing request id instead of ringing the group twice.
  select * into v_existing from public.call_history where id = v_id;
  if found then
    if v_existing.caller_id <> p_caller_id
       or v_existing.chat_id is distinct from p_chat_id
       or v_existing.type <> p_type then
      return jsonb_build_object('error','INVALID_REQUEST_ID');
    end if;
    if v_existing.ended_at is not null
       or v_existing.status not in ('calling','ringing','connecting','connected','accepted','reconnecting') then
      return jsonb_build_object('error','CALL_ALREADY_FINISHED');
    end if;
    return jsonb_build_object('call_id',v_existing.id,'room_id',v_existing.room_id,
      'status',v_existing.status,'caller_id',p_caller_id,'call_type',p_type,
      'participant_ids',to_jsonb(coalesce(v_existing.participant_ids,'{}'::text[])),
      'replayed',true);
  end if;

  -- Busy check: the caller must not already be on a live call. Other members
  -- are allowed to be busy; they simply will not answer.
  if exists (
    select 1 from public.call_history h
    where h.ended_at is null
      and (h.caller_id = p_caller_id or h.callee_id = p_caller_id
           or p_caller_id::text = any(coalesce(h.participant_ids,'{}'::text[])))
      and (
        (h.status in ('calling','ringing','connecting')
          and coalesce(h.started_at,h.created_at) > v_now - interval '2 minutes')
        or (h.status in ('connected','reconnecting','accepted')
          and ((h.last_heartbeat_at is not null and h.last_heartbeat_at > v_now - interval '2 minutes')
            or (h.last_heartbeat_at is null and coalesce(h.started_at,h.created_at) > v_now - interval '12 hours')))
      )
  ) then
    return jsonb_build_object('error','BUSY','message','BUSY');
  end if;

  v_room := 'gaga_call_' || replace(v_id::text,'-','');

  insert into public.call_history(id,chat_id,caller_id,callee_id,type,status,participant_ids,room_id,started_at)
    values(v_id,p_chat_id,p_caller_id,null,p_type,'ringing',
           array[p_caller_id::text] || v_ring, v_room, v_now);

  -- The signaling row is keyed on a single callee; for a group call it records
  -- the caller and the first ring target so existing readers keep working.
  insert into public.call_signaling(call_id,caller_id,callee_id,caller_ice,callee_ice,room_id)
    values(v_id,p_caller_id,v_ring[1]::uuid,'[]'::jsonb,'[]'::jsonb,v_room);

  return jsonb_build_object('call_id',v_id,'room_id',v_room,'status','ringing',
    'caller_id',p_caller_id,'call_type',p_type,
    'participant_ids',to_jsonb(array[p_caller_id::text] || v_ring),
    'replayed',false);
end $$;

revoke all on function public.gaga_create_group_call(text,text,uuid,uuid) from public,anon,authenticated;
grant execute on function public.gaga_create_group_call(text,text,uuid,uuid) to service_role;

-- -----------------------------------------------------------------------------
-- Participant-aware touch/finish.
--
-- The 1:1 versions matched only caller_id/callee_id, so a group member who
-- joined could neither refresh the heartbeat nor end the call. These replace
-- the definitions from 20261013000000 and additionally accept any id listed in
-- participant_ids. Behaviour for 1:1 calls is unchanged.
-- -----------------------------------------------------------------------------
create or replace function public.gaga_touch_call(p_call_id uuid)
returns boolean language plpgsql security invoker set search_path = '' as $$
begin
  update public.call_history set status='connected',last_heartbeat_at=now()
  where id=p_call_id and ended_at is null
    and (caller_id=(select auth.uid())
         or callee_id=(select auth.uid())
         or (select auth.uid())::text = any(coalesce(participant_ids,'{}'::text[])))
    and status in ('calling','ringing','connecting','connected','accepted','reconnecting');
  return found;
end $$;
revoke all on function public.gaga_touch_call(uuid) from public,anon;
grant execute on function public.gaga_touch_call(uuid) to authenticated;

create or replace function public.gaga_finish_call(p_call_id uuid,p_status text,p_duration_seconds integer default 0)
returns boolean language plpgsql security invoker set search_path = '' as $$
declare v_status text := case when p_status='rejected' then 'declined' else p_status end;
begin
  if v_status is null or v_status not in ('ended','declined','missed','cancelled','timeout','busy','failed') then
    raise exception 'Invalid terminal call status' using errcode='22023';
  end if;
  update public.call_history set status=v_status,ended_at=now(),
    duration=greatest(0,least(coalesce(p_duration_seconds,0),86400))
  where id=p_call_id and ended_at is null
    and (caller_id=(select auth.uid())
         or callee_id=(select auth.uid())
         or (select auth.uid())::text = any(coalesce(participant_ids,'{}'::text[])));
  return found;
end $$;
revoke all on function public.gaga_finish_call(uuid,text,integer) from public,anon;
grant execute on function public.gaga_finish_call(uuid,text,integer) to authenticated;

-- Refresh PostgREST's schema cache so the new signature is immediately callable.
notify pgrst, 'reload schema';
