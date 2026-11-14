-- Minimal Supabase-like harness for the financial-ledger migration.
-- Emulates: roles, auth.uid(), public.users, public.blocked_users, and the
-- Supabase default table grants. Nothing here touches production.
--
-- Deliberately does NOT pre-create any financial_* table: the migration under
-- test must be self-sufficient.

do $$
begin
  if not exists (select 1 from pg_roles where rolname = 'anon') then create role anon nologin; end if;
  if not exists (select 1 from pg_roles where rolname = 'authenticated') then create role authenticated nologin; end if;
  if not exists (select 1 from pg_roles where rolname = 'service_role') then create role service_role nologin; end if;
end $$;

create schema if not exists auth;

create table if not exists auth.users (
  id uuid primary key default gen_random_uuid(),
  email text
);

create or replace function auth.uid() returns uuid
language sql stable as $$
  select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid
$$;

create or replace function auth.role() returns text
language sql stable as $$
  select nullif(current_setting('request.jwt.claim.role', true), '')
$$;

create table if not exists public.users (
  id uuid primary key default gen_random_uuid(),
  email text
);

create table if not exists public.blocked_users (
  blocker_id uuid not null,
  blocked_id uuid not null,
  created_at timestamptz default now(),
  primary key (blocker_id, blocked_id)
);

-- Emulate Supabase's permissive default grants; the migration's REVOKEs must
-- land afterwards to be meaningful.
grant usage on schema public to anon, authenticated;
grant all on all tables in schema public to anon, authenticated;

-- ---------------------------------------------------------------------------
-- Test helpers
-- ---------------------------------------------------------------------------
create schema if not exists test_helpers;

create or replace function test_helpers.act_as(p_uid uuid)
returns void language plpgsql as $$
begin
  perform set_config('request.jwt.claim.sub', p_uid::text, false);
  perform set_config('request.jwt.claim.role', 'authenticated', false);
  execute 'set role authenticated';
end $$;

create or replace function test_helpers.act_as_service()
returns void language plpgsql as $$
begin
  perform set_config('request.jwt.claim.sub', '', false);
  perform set_config('request.jwt.claim.role', 'service_role', false);
  execute 'set role service_role';
end $$;

create or replace function test_helpers.reset_role()
returns void language plpgsql as $$
begin
  execute 'reset role';
  perform set_config('request.jwt.claim.sub', '', false);
  perform set_config('request.jwt.claim.role', '', false);
end $$;

create or replace function test_helpers.expect_error(p_sql text, p_label text, p_expected text default null)
returns void language plpgsql as $$
declare
  v_msg text;
begin
  begin
    execute p_sql;
  exception when others then
    v_msg := sqlerrm;
    if p_expected is not null and position(p_expected in v_msg) = 0 then
      raise exception 'FAIL %: expected error containing "%", got "%"', p_label, p_expected, v_msg;
    end if;
    raise notice 'PASS %: rejected (%)', p_label, v_msg;
    return;
  end;
  raise exception 'FAIL %: statement was allowed', p_label;
end $$;

create or replace function test_helpers.expect_true(p_condition boolean, p_label text)
returns void language plpgsql as $$
begin
  if p_condition is not true then
    raise exception 'FAIL %: condition was not true', p_label;
  end if;
  raise notice 'PASS %', p_label;
end $$;

grant usage on schema test_helpers to authenticated, service_role;
grant execute on all functions in schema test_helpers to authenticated, service_role;
