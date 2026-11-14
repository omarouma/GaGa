-- ============================================================================
-- GaGa Wallet — Financial Foundation (Roadmap PR 01 + PR 02 + PR 03)
-- ============================================================================
-- Implements the accounting core described in
-- docs/GAGA_WALLET_FINANCIAL_FOUNDATION.md and the "Final Implementation
-- Roadmap" (sections 3, 4, 6, 9):
--
--   * multi-asset registry with explicit precision and enablement
--   * chart of accounts (user / merchant / provider / internal / fee / suspense)
--   * immutable double-entry journals and entries
--   * holds so pending funds cannot be spent twice
--   * payment intents + quotes with server-side idempotency
--   * provider events with signature flag and replay deduplication
--   * country / asset / method capability matrix (deny by default)
--   * configurable fee rules
--   * KYC profiles, merchant accounts, payment requests, red packets,
--     refunds/disputes and reconciliation runs
--
-- DESIGN RULES (non-negotiable, from the roadmap):
--   1. No client-side balance mutation. Every balance change is a journal post
--      executed inside a SECURITY DEFINER function.
--   2. Every journal balances per asset. USD is never netted against USDT.
--   3. Journals are append-only. Corrections are compensating entries.
--   4. Idempotency is server-enforced: same key + same payload => same result;
--      same key + different payload => rejected.
--   5. Real-money assets are DISABLED by default and country capabilities deny
--      by default. Nothing becomes spendable until an operator enables an
--      asset + country + method after provider and legal approval.
--
-- This migration is additive. The legacy coin wallet
-- (public.wallets / public.wallet_transactions / wallet_transfer) is untouched
-- so GaGa Coins keep working exactly as before.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 0. Shared helpers
-- ---------------------------------------------------------------------------
create or replace function public.financial_touch_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at := timezone('utc', now());
  return new;
end;
$$;

-- Reject any UPDATE/DELETE on an append-only financial table.
create or replace function public.financial_reject_mutation()
returns trigger
language plpgsql
as $$
begin
  raise exception 'append_only_violation: % rows cannot be modified or deleted', tg_table_name
    using errcode = '42501';
end;
$$;

-- Stable hash of a jsonb payload, used to bind an idempotency key to its body.
create or replace function public.financial_payload_hash(p_payload jsonb)
returns text
language sql
immutable
as $$
  select encode(sha256(convert_to(coalesce(p_payload, '{}'::jsonb)::text, 'UTF8')), 'hex');
$$;

-- ---------------------------------------------------------------------------
-- 1. Asset registry
-- ---------------------------------------------------------------------------
create table if not exists public.financial_assets (
  code            text primary key,                      -- 'USD', 'USDT', 'USDC', 'GGC'
  kind            text not null check (kind in ('fiat', 'crypto', 'internal')),
  symbol          text not null,
  decimals        int  not null check (decimals between 0 and 18),
  network         text,                                  -- 'ethereum', 'tron', 'bsc', null for fiat
  is_enabled      boolean not null default false,        -- deny by default
  requires_kyc    boolean not null default true,
  min_amount      numeric(38,18) not null default 0,
  max_amount      numeric(38,18),
  metadata        jsonb not null default '{}'::jsonb,
  created_at      timestamptz not null default timezone('utc', now()),
  updated_at      timestamptz not null default timezone('utc', now())
);

insert into public.financial_assets (code, kind, symbol, decimals, network, is_enabled, requires_kyc)
values
  ('USD',  'fiat',     'US Dollar',      2,  null,        false, true),
  ('USDT', 'crypto',   'Tether USD',     6,  'tron',      false, true),
  ('USDC', 'crypto',   'USD Coin',       6,  'ethereum',  false, true),
  ('GGC',  'internal', 'GaGa Coins',     0,  null,        false, false)
on conflict (code) do nothing;

drop trigger if exists financial_assets_touch on public.financial_assets;
create trigger financial_assets_touch before update on public.financial_assets
  for each row execute function public.financial_touch_updated_at();

-- ---------------------------------------------------------------------------
-- 2. Chart of accounts
-- ---------------------------------------------------------------------------
create table if not exists public.financial_accounts (
  id              uuid primary key default gen_random_uuid(),
  owner_user_id   uuid references auth.users(id) on delete restrict,
  merchant_id     uuid,
  account_type    text not null check (account_type in
                    ('user','merchant','provider','internal','fee','suspense')),
  asset_code      text not null references public.financial_assets(code),
  provider_id     text,
  provider_ref    text,
  status          text not null default 'active'
                    check (status in ('active','frozen','closed')),
  -- Cached balance maintained inside financial_post_journal under a row lock.
  -- The authoritative value is always re-derivable from financial_entries.
  balance         numeric(38,18) not null default 0,
  held            numeric(38,18) not null default 0,
  created_at      timestamptz not null default timezone('utc', now()),
  updated_at      timestamptz not null default timezone('utc', now()),
  -- Only customer-facing accounts must stay non-negative. Internal, fee,
  -- suspense and provider accounts are contra/receivable accounts and may
  -- legitimately carry a negative balance (e.g. a deposit debits suspense
  -- before the provider cash is swept in).
  constraint financial_accounts_balance_non_negative check (
    balance >= 0 or account_type in ('provider','internal','fee','suspense')),
  constraint financial_accounts_held_non_negative check (held >= 0),
  constraint financial_accounts_held_within_balance check (
    held <= balance or account_type in ('provider','internal','fee','suspense'))
);

create unique index if not exists financial_accounts_user_asset_idx
  on public.financial_accounts (owner_user_id, asset_code)
  where account_type = 'user';

create unique index if not exists financial_accounts_internal_asset_idx
  on public.financial_accounts (account_type, asset_code)
  where account_type in ('internal','fee','suspense');

create index if not exists financial_accounts_owner_idx
  on public.financial_accounts (owner_user_id);

drop trigger if exists financial_accounts_touch on public.financial_accounts;
create trigger financial_accounts_touch before update on public.financial_accounts
  for each row execute function public.financial_touch_updated_at();

-- ---------------------------------------------------------------------------
-- 3. Journals and entries (immutable double entry)
-- ---------------------------------------------------------------------------
create table if not exists public.financial_journals (
  id                uuid primary key default gen_random_uuid(),
  kind              text not null check (kind in
                      ('transfer','deposit','withdrawal','merchant_payment',
                       'fee','refund','reversal','adjustment','red_packet',
                       'split_bill','payout')),
  status            text not null default 'posted'
                      check (status in ('posted','reversed')),
  asset_code        text not null references public.financial_assets(code),
  amount            numeric(38,18) not null check (amount > 0),
  reference         text,
  payment_intent_id uuid,
  reverses_journal_id uuid references public.financial_journals(id),
  idempotency_key   text,
  payload_hash      text,
  metadata          jsonb not null default '{}'::jsonb,
  created_by        uuid,
  created_at        timestamptz not null default timezone('utc', now())
);

create unique index if not exists financial_journals_idem_idx
  on public.financial_journals (idempotency_key)
  where idempotency_key is not null;

create index if not exists financial_journals_created_idx
  on public.financial_journals (created_at desc);

create table if not exists public.financial_entries (
  id           uuid primary key default gen_random_uuid(),
  journal_id   uuid not null references public.financial_journals(id) on delete restrict,
  account_id   uuid not null references public.financial_accounts(id) on delete restrict,
  asset_code   text not null references public.financial_assets(code),
  direction    text not null check (direction in ('debit','credit')),
  amount       numeric(38,18) not null check (amount > 0),
  created_at   timestamptz not null default timezone('utc', now())
);

create index if not exists financial_entries_journal_idx on public.financial_entries (journal_id);
create index if not exists financial_entries_account_idx on public.financial_entries (account_id, created_at desc);

drop trigger if exists financial_journals_immutable on public.financial_journals;
create trigger financial_journals_immutable
  before update or delete on public.financial_journals
  for each row execute function public.financial_reject_mutation();

drop trigger if exists financial_entries_immutable on public.financial_entries;
create trigger financial_entries_immutable
  before update or delete on public.financial_entries
  for each row execute function public.financial_reject_mutation();

-- ---------------------------------------------------------------------------
-- 4. Holds
-- ---------------------------------------------------------------------------
create table if not exists public.financial_holds (
  id                uuid primary key default gen_random_uuid(),
  account_id        uuid not null references public.financial_accounts(id) on delete restrict,
  asset_code        text not null references public.financial_assets(code),
  amount            numeric(38,18) not null check (amount > 0),
  status            text not null default 'active'
                      check (status in ('active','captured','released','expired')),
  payment_intent_id uuid,
  idempotency_key   text,
  expires_at        timestamptz not null default (timezone('utc', now()) + interval '15 minutes'),
  created_at        timestamptz not null default timezone('utc', now()),
  updated_at        timestamptz not null default timezone('utc', now())
);

create index if not exists financial_holds_active_idx
  on public.financial_holds (account_id) where status = 'active';

drop trigger if exists financial_holds_touch on public.financial_holds;
create trigger financial_holds_touch before update on public.financial_holds
  for each row execute function public.financial_touch_updated_at();

-- ---------------------------------------------------------------------------
-- 5. Quotes, payment intents, provider plumbing
-- ---------------------------------------------------------------------------
create table if not exists public.financial_quotes (
  id             uuid primary key default gen_random_uuid(),
  user_id        uuid not null references auth.users(id) on delete cascade,
  asset_code     text not null references public.financial_assets(code),
  kind           text not null check (kind in
                   ('transfer','deposit','withdrawal','merchant_payment','exchange')),
  amount         numeric(38,18) not null check (amount > 0),
  fee_amount     numeric(38,18) not null default 0 check (fee_amount >= 0),
  total_amount   numeric(38,18) not null check (total_amount > 0),
  rate           numeric(38,18),
  from_asset     text references public.financial_assets(code),
  expires_at     timestamptz not null default (timezone('utc', now()) + interval '60 seconds'),
  consumed       boolean not null default false,
  created_at     timestamptz not null default timezone('utc', now())
);

create table if not exists public.payment_intents (
  id                 uuid primary key default gen_random_uuid(),
  user_id            uuid not null references auth.users(id) on delete cascade,
  counterparty_id    uuid references auth.users(id) on delete set null,
  kind               text not null check (kind in
                       ('transfer','deposit','withdrawal','merchant_payment','refund')),
  asset_code         text not null references public.financial_assets(code),
  amount             numeric(38,18) not null check (amount > 0),
  fee_amount         numeric(38,18) not null default 0 check (fee_amount >= 0),
  status             text not null default 'created' check (status in
                       ('created','quoted','authorized','pending_settlement',
                        'settled','failed','expired','reversed')),
  quote_id           uuid references public.financial_quotes(id),
  hold_id            uuid references public.financial_holds(id),
  journal_id         uuid references public.financial_journals(id),
  provider_id        text,
  provider_ref       text,
  idempotency_key    text not null,
  payload_hash       text not null,
  failure_code       text,
  metadata           jsonb not null default '{}'::jsonb,
  created_at         timestamptz not null default timezone('utc', now()),
  updated_at         timestamptz not null default timezone('utc', now())
);

create unique index if not exists payment_intents_user_idem_idx
  on public.payment_intents (user_id, idempotency_key);

create index if not exists payment_intents_status_idx
  on public.payment_intents (status, created_at desc);

drop trigger if exists payment_intents_touch on public.payment_intents;
create trigger payment_intents_touch before update on public.payment_intents
  for each row execute function public.financial_touch_updated_at();

create table if not exists public.provider_accounts (
  id             uuid primary key default gen_random_uuid(),
  provider_id    text not null,
  user_id        uuid references auth.users(id) on delete cascade,
  external_ref   text not null,
  asset_code     text references public.financial_assets(code),
  status         text not null default 'pending'
                   check (status in ('pending','active','restricted','closed')),
  metadata       jsonb not null default '{}'::jsonb,
  created_at     timestamptz not null default timezone('utc', now()),
  unique (provider_id, external_ref)
);

create table if not exists public.provider_events (
  id              uuid primary key default gen_random_uuid(),
  provider_id     text not null,
  event_id        text not null,
  event_type      text not null,
  payment_intent_id uuid references public.payment_intents(id),
  amount          numeric(38,18),
  asset_code      text,
  signature_valid boolean not null default false,
  processed       boolean not null default false,
  processing_note text,
  payload         jsonb not null default '{}'::jsonb,
  received_at     timestamptz not null default timezone('utc', now()),
  unique (provider_id, event_id)
);

-- ---------------------------------------------------------------------------
-- 6. Country capabilities, fee rules, KYC, merchants
-- ---------------------------------------------------------------------------
create table if not exists public.country_capabilities (
  country_code   text not null,                          -- ISO-3166 alpha-2
  asset_code     text not null references public.financial_assets(code),
  method         text not null,                          -- 'bank','card','p2p','crypto','payout'
  is_enabled     boolean not null default false,         -- deny by default
  kyc_required   boolean not null default true,
  min_amount     numeric(38,18) not null default 0,
  max_amount     numeric(38,18),
  daily_limit    numeric(38,18),
  legal_basis    text,
  updated_at     timestamptz not null default timezone('utc', now()),
  primary key (country_code, asset_code, method)
);

create table if not exists public.fee_rules (
  id             uuid primary key default gen_random_uuid(),
  country_code   text,
  asset_code     text references public.financial_assets(code),
  method         text,
  kind           text not null check (kind in ('transfer','deposit','withdrawal','merchant_payment','exchange')),
  fee_type       text not null default 'percent' check (fee_type in ('flat','percent')),
  fee_value      numeric(38,18) not null default 0 check (fee_value >= 0),
  min_fee        numeric(38,18) not null default 0,
  max_fee        numeric(38,18),
  merchant_tier  text,
  is_active      boolean not null default true,
  created_at     timestamptz not null default timezone('utc', now())
);

create table if not exists public.kyc_profiles (
  user_id        uuid primary key references auth.users(id) on delete cascade,
  provider_id    text,
  status         text not null default 'unverified'
                   check (status in ('unverified','pending','verified','rejected','expired')),
  level          int not null default 0,
  country_code   text,
  verified_at    timestamptz,
  expires_at     timestamptz,
  rejection_reason text,
  metadata       jsonb not null default '{}'::jsonb,
  updated_at     timestamptz not null default timezone('utc', now())
);

create table if not exists public.merchant_accounts (
  id             uuid primary key default gen_random_uuid(),
  owner_user_id  uuid not null references auth.users(id) on delete cascade,
  display_name   text not null,
  status         text not null default 'pending'
                   check (status in ('pending','active','suspended','closed')),
  country_code   text,
  settlement_asset text references public.financial_assets(code),
  fee_rule_id    uuid references public.fee_rules(id),
  metadata       jsonb not null default '{}'::jsonb,
  created_at     timestamptz not null default timezone('utc', now()),
  unique (owner_user_id)
);

-- ---------------------------------------------------------------------------
-- 7. Chat payment objects
-- ---------------------------------------------------------------------------
create table if not exists public.payment_requests (
  id             uuid primary key default gen_random_uuid(),
  requester_id   uuid not null references auth.users(id) on delete cascade,
  payer_id       uuid references auth.users(id) on delete set null,
  conversation_id uuid,
  asset_code     text not null references public.financial_assets(code),
  amount         numeric(38,18) not null check (amount > 0),
  purpose        text,
  status         text not null default 'open'
                   check (status in ('open','paid','declined','expired','cancelled')),
  due_at         timestamptz,
  expires_at     timestamptz,
  paid_intent_id uuid references public.payment_intents(id),
  created_at     timestamptz not null default timezone('utc', now())
);

create table if not exists public.red_packets (
  id             uuid primary key default gen_random_uuid(),
  sender_id      uuid not null references auth.users(id) on delete cascade,
  conversation_id uuid,
  asset_code     text not null references public.financial_assets(code),
  total_amount   numeric(38,18) not null check (total_amount > 0),
  remaining_amount numeric(38,18) not null check (remaining_amount >= 0),
  split_mode     text not null default 'equal' check (split_mode in ('equal','random')),
  total_claims   int not null default 1 check (total_claims > 0),
  claimed_count  int not null default 0 check (claimed_count >= 0),
  status         text not null default 'open'
                   check (status in ('open','exhausted','expired','refunded')),
  expires_at     timestamptz not null default (timezone('utc', now()) + interval '24 hours'),
  funding_intent_id uuid references public.payment_intents(id),
  created_at     timestamptz not null default timezone('utc', now())
);

create table if not exists public.red_packet_claims (
  id             uuid primary key default gen_random_uuid(),
  red_packet_id  uuid not null references public.red_packets(id) on delete cascade,
  claimer_id     uuid not null references auth.users(id) on delete cascade,
  amount         numeric(38,18) not null check (amount > 0),
  journal_id     uuid references public.financial_journals(id),
  created_at     timestamptz not null default timezone('utc', now()),
  unique (red_packet_id, claimer_id)
);

create table if not exists public.refunds_disputes (
  id             uuid primary key default gen_random_uuid(),
  payment_intent_id uuid not null references public.payment_intents(id),
  opened_by      uuid references auth.users(id) on delete set null,
  kind           text not null check (kind in ('refund','dispute','chargeback')),
  amount         numeric(38,18) not null check (amount > 0),
  status         text not null default 'open'
                   check (status in ('open','approved','rejected','refunded','closed')),
  reason         text,
  resolution_note text,
  journal_id     uuid references public.financial_journals(id),
  created_at     timestamptz not null default timezone('utc', now()),
  updated_at     timestamptz not null default timezone('utc', now())
);

create table if not exists public.reconciliation_runs (
  id             uuid primary key default gen_random_uuid(),
  provider_id    text not null,
  asset_code     text references public.financial_assets(code),
  window_start   timestamptz not null,
  window_end     timestamptz not null,
  matched_count  int not null default 0,
  unmatched_count int not null default 0,
  imbalance      numeric(38,18) not null default 0,
  status         text not null default 'running'
                   check (status in ('running','balanced','exception','failed')),
  report         jsonb not null default '{}'::jsonb,
  created_at     timestamptz not null default timezone('utc', now())
);

-- ---------------------------------------------------------------------------
-- 8. RLS: users read only their own financial objects; no direct writes
-- ---------------------------------------------------------------------------
alter table public.financial_assets        enable row level security;
alter table public.financial_accounts      enable row level security;
alter table public.financial_journals      enable row level security;
alter table public.financial_entries       enable row level security;
alter table public.financial_holds         enable row level security;
alter table public.financial_quotes        enable row level security;
alter table public.payment_intents         enable row level security;
alter table public.provider_accounts       enable row level security;
alter table public.provider_events         enable row level security;
alter table public.country_capabilities    enable row level security;
alter table public.fee_rules               enable row level security;
alter table public.kyc_profiles            enable row level security;
alter table public.merchant_accounts       enable row level security;
alter table public.payment_requests        enable row level security;
alter table public.red_packets             enable row level security;
alter table public.red_packet_claims       enable row level security;
alter table public.refunds_disputes        enable row level security;
alter table public.reconciliation_runs     enable row level security;

drop policy if exists financial_assets_read on public.financial_assets;
create policy financial_assets_read on public.financial_assets
  for select to authenticated using (true);

drop policy if exists financial_accounts_select_own on public.financial_accounts;
create policy financial_accounts_select_own on public.financial_accounts
  for select to authenticated using (owner_user_id = auth.uid());

drop policy if exists financial_entries_select_own on public.financial_entries;
create policy financial_entries_select_own on public.financial_entries
  for select to authenticated using (
    exists (
      select 1 from public.financial_accounts a
       where a.id = financial_entries.account_id
         and a.owner_user_id = auth.uid()
    )
  );

drop policy if exists financial_journals_select_own on public.financial_journals;
create policy financial_journals_select_own on public.financial_journals
  for select to authenticated using (
    exists (
      select 1
        from public.financial_entries e
        join public.financial_accounts a on a.id = e.account_id
       where e.journal_id = financial_journals.id
         and a.owner_user_id = auth.uid()
    )
  );

drop policy if exists financial_holds_select_own on public.financial_holds;
create policy financial_holds_select_own on public.financial_holds
  for select to authenticated using (
    exists (
      select 1 from public.financial_accounts a
       where a.id = financial_holds.account_id
         and a.owner_user_id = auth.uid()
    )
  );

drop policy if exists financial_quotes_select_own on public.financial_quotes;
create policy financial_quotes_select_own on public.financial_quotes
  for select to authenticated using (user_id = auth.uid());

drop policy if exists payment_intents_select_own on public.payment_intents;
create policy payment_intents_select_own on public.payment_intents
  for select to authenticated using (user_id = auth.uid() or counterparty_id = auth.uid());

drop policy if exists kyc_profiles_select_own on public.kyc_profiles;
create policy kyc_profiles_select_own on public.kyc_profiles
  for select to authenticated using (user_id = auth.uid());

drop policy if exists merchant_accounts_select_own on public.merchant_accounts;
create policy merchant_accounts_select_own on public.merchant_accounts
  for select to authenticated using (owner_user_id = auth.uid());

drop policy if exists payment_requests_select_party on public.payment_requests;
create policy payment_requests_select_party on public.payment_requests
  for select to authenticated using (requester_id = auth.uid() or payer_id = auth.uid());

drop policy if exists red_packets_select_participant on public.red_packets;
create policy red_packets_select_participant on public.red_packets
  for select to authenticated using (
    sender_id = auth.uid()
    or exists (select 1 from public.red_packet_claims c
                where c.red_packet_id = red_packets.id and c.claimer_id = auth.uid())
  );

drop policy if exists red_packet_claims_select_own on public.red_packet_claims;
create policy red_packet_claims_select_own on public.red_packet_claims
  for select to authenticated using (claimer_id = auth.uid());

drop policy if exists refunds_disputes_select_party on public.refunds_disputes;
create policy refunds_disputes_select_party on public.refunds_disputes
  for select to authenticated using (
    exists (select 1 from public.payment_intents p
             where p.id = refunds_disputes.payment_intent_id
               and (p.user_id = auth.uid() or p.counterparty_id = auth.uid()))
  );

drop policy if exists country_capabilities_read on public.country_capabilities;
create policy country_capabilities_read on public.country_capabilities
  for select to authenticated using (true);

drop policy if exists fee_rules_read on public.fee_rules;
create policy fee_rules_read on public.fee_rules
  for select to authenticated using (is_active);

-- Client roles: read-only. All writes go through SECURITY DEFINER functions.
do $$
declare t text;
begin
  foreach t in array array[
    'financial_assets','financial_accounts','financial_journals','financial_entries',
    'financial_holds','financial_quotes','payment_intents','provider_accounts',
    'provider_events','country_capabilities','fee_rules','kyc_profiles',
    'merchant_accounts','payment_requests','red_packets','red_packet_claims',
    'refunds_disputes','reconciliation_runs'
  ]
  loop
    execute format('revoke all on public.%I from anon, authenticated', t);
    execute format('grant select on public.%I to authenticated', t);
  end loop;
end $$;

-- ---------------------------------------------------------------------------
-- 9. Account resolution helpers
-- ---------------------------------------------------------------------------
create or replace function public.financial_ensure_user_account(
  p_user_id uuid,
  p_asset_code text
)
returns uuid
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_id uuid;
begin
  select id into v_id
    from public.financial_accounts
   where owner_user_id = p_user_id
     and asset_code = p_asset_code
     and account_type = 'user';

  if v_id is not null then
    return v_id;
  end if;

  insert into public.financial_accounts (owner_user_id, account_type, asset_code)
  values (p_user_id, 'user', p_asset_code)
  on conflict (owner_user_id, asset_code) where account_type = 'user'
  do update set updated_at = now()
  returning id into v_id;

  return v_id;
end;
$$;

create or replace function public.financial_internal_account(
  p_account_type text,
  p_asset_code text
)
returns uuid
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_id uuid;
begin
  select id into v_id
    from public.financial_accounts
   where account_type = p_account_type
     and asset_code = p_asset_code;

  if v_id is not null then
    return v_id;
  end if;

  insert into public.financial_accounts (account_type, asset_code)
  values (p_account_type, p_asset_code)
  on conflict (account_type, asset_code) where account_type in ('internal','fee','suspense')
  do update set updated_at = now()
  returning id into v_id;

  return v_id;
end;
$$;

-- ---------------------------------------------------------------------------
-- 10. financial_post_journal — the only way balances change
-- ---------------------------------------------------------------------------
-- p_entries: [{"account_id": "...", "direction": "debit"|"credit", "amount": 20.00}, ...]
-- All entries must share the journal asset. Debits must equal credits exactly.
create or replace function public.financial_post_journal(
  p_kind text,
  p_asset_code text,
  p_entries jsonb,
  p_idempotency_key text default null,
  p_payload_hash text default null,
  p_reference text default null,
  p_payment_intent_id uuid default null,
  p_reverses_journal_id uuid default null,
  p_metadata jsonb default '{}'::jsonb
)
returns uuid
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_journal_id uuid;
  v_existing_id uuid;
  v_existing_hash text;
  v_debits numeric(38,18) := 0;
  v_credits numeric(38,18) := 0;
  v_amount numeric(38,18);
  v_entry record;
  v_account public.financial_accounts%rowtype;
begin
  if p_asset_code is null or not exists (select 1 from public.financial_assets where code = p_asset_code) then
    raise exception 'unknown_asset: %', p_asset_code using errcode = '22023';
  end if;

  if p_entries is null or jsonb_typeof(p_entries) <> 'array' or jsonb_array_length(p_entries) < 2 then
    raise exception 'journal_requires_at_least_two_entries' using errcode = '22023';
  end if;

  -- Idempotency short-circuit (serialised by the unique index).
  if p_idempotency_key is not null and p_idempotency_key <> '' then
    select id, payload_hash into v_existing_id, v_existing_hash
      from public.financial_journals
     where idempotency_key = p_idempotency_key;

    if v_existing_id is not null then
      if p_payload_hash is not null and v_existing_hash is not null and v_existing_hash <> p_payload_hash then
        raise exception 'idempotency_key_reuse_with_different_payload' using errcode = '22023';
      end if;
      return v_existing_id;
    end if;
  end if;

  -- Validate entries and total them.
  for v_entry in
    select (e->>'account_id')::uuid as account_id,
           (e->>'direction') as direction,
           (e->>'amount')::numeric as amount
      from jsonb_array_elements(p_entries) e
  loop
    if v_entry.direction not in ('debit','credit') then
      raise exception 'invalid_direction: %', v_entry.direction using errcode = '22023';
    end if;
    if v_entry.amount is null or v_entry.amount <= 0 then
      raise exception 'entry_amount_must_be_positive' using errcode = '22023';
    end if;
    if v_entry.direction = 'debit' then
      v_debits := v_debits + v_entry.amount;
    else
      v_credits := v_credits + v_entry.amount;
    end if;
  end loop;

  if v_debits <> v_credits then
    raise exception 'unbalanced_journal: debits % <> credits %', v_debits, v_credits
      using errcode = '22023';
  end if;

  v_amount := v_debits;

  insert into public.financial_journals
    (kind, asset_code, amount, reference, payment_intent_id, reverses_journal_id,
     idempotency_key, payload_hash, metadata, created_by)
  values
    (p_kind, p_asset_code, v_amount, p_reference, p_payment_intent_id, p_reverses_journal_id,
     nullif(p_idempotency_key, ''), p_payload_hash, coalesce(p_metadata, '{}'::jsonb), auth.uid())
  returning id into v_journal_id;

  -- Lock accounts in a deterministic order to avoid deadlocks.
  perform 1 from public.financial_accounts
   where id in (select (e->>'account_id')::uuid from jsonb_array_elements(p_entries) e)
   order by id
     for update;

  for v_entry in
    select (e->>'account_id')::uuid as account_id,
           (e->>'direction') as direction,
           (e->>'amount')::numeric as amount
      from jsonb_array_elements(p_entries) e
  loop
    select * into v_account from public.financial_accounts where id = v_entry.account_id;

    if v_account.id is null then
      raise exception 'unknown_account: %', v_entry.account_id using errcode = '22023';
    end if;
    if v_account.asset_code <> p_asset_code then
      raise exception 'asset_mismatch: account % is %, journal is %',
        v_entry.account_id, v_account.asset_code, p_asset_code using errcode = '22023';
    end if;
    if v_account.status <> 'active' then
      raise exception 'account_not_active: %', v_entry.account_id using errcode = '42501';
    end if;

    if v_entry.direction = 'debit' then
      -- Customer-facing accounts can never be overdrawn. Internal contra
      -- accounts (suspense/provider/fee/internal) may go negative by design.
      if v_account.account_type in ('user','merchant')
         and v_account.balance - v_entry.amount < 0 then
        raise exception 'insufficient_funds: account % balance % < %',
          v_entry.account_id, v_account.balance, v_entry.amount using errcode = '22023';
      end if;
      update public.financial_accounts
         set balance = balance - v_entry.amount
       where id = v_entry.account_id;
    else
      update public.financial_accounts
         set balance = balance + v_entry.amount
       where id = v_entry.account_id;
    end if;

    insert into public.financial_entries (journal_id, account_id, asset_code, direction, amount)
    values (v_journal_id, v_entry.account_id, p_asset_code, v_entry.direction, v_entry.amount);
  end loop;

  return v_journal_id;
end;
$$;

revoke all on function public.financial_post_journal(text, text, jsonb, text, text, text, uuid, uuid, jsonb) from public, anon, authenticated;
grant execute on function public.financial_post_journal(text, text, jsonb, text, text, text, uuid, uuid, jsonb) to service_role;

-- ---------------------------------------------------------------------------
-- 11. Holds
-- ---------------------------------------------------------------------------
create or replace function public.financial_place_hold(
  p_account_id uuid,
  p_amount numeric,
  p_payment_intent_id uuid default null,
  p_idempotency_key text default null,
  p_ttl interval default interval '15 minutes'
)
returns uuid
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_account public.financial_accounts%rowtype;
  v_hold_id uuid;
begin
  if p_amount is null or p_amount <= 0 then
    raise exception 'hold_amount_must_be_positive' using errcode = '22023';
  end if;

  select * into v_account from public.financial_accounts where id = p_account_id for update;
  if v_account.id is null then
    raise exception 'unknown_account' using errcode = '22023';
  end if;

  if v_account.balance - v_account.held < p_amount then
    raise exception 'insufficient_available_funds' using errcode = '22023';
  end if;

  update public.financial_accounts set held = held + p_amount where id = p_account_id;

  insert into public.financial_holds
    (account_id, asset_code, amount, payment_intent_id, idempotency_key, expires_at)
  values
    (p_account_id, v_account.asset_code, p_amount, p_payment_intent_id,
     nullif(p_idempotency_key, ''), timezone('utc', now()) + coalesce(p_ttl, interval '15 minutes'))
  returning id into v_hold_id;

  return v_hold_id;
end;
$$;

revoke all on function public.financial_place_hold(uuid, numeric, uuid, text, interval) from public, anon, authenticated;
grant execute on function public.financial_place_hold(uuid, numeric, uuid, text, interval) to service_role;

create or replace function public.financial_release_hold(
  p_hold_id uuid,
  p_reason text default 'released'
)
returns boolean
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_hold public.financial_holds%rowtype;
begin
  select * into v_hold from public.financial_holds where id = p_hold_id for update;
  if v_hold.id is null then
    raise exception 'unknown_hold' using errcode = '22023';
  end if;
  if v_hold.status <> 'active' then
    return false;
  end if;

  update public.financial_accounts
     set held = greatest(held - v_hold.amount, 0)
   where id = v_hold.account_id;

  update public.financial_holds
     set status = case when p_reason = 'expired' then 'expired' else 'released' end
   where id = p_hold_id;

  return true;
end;
$$;

revoke all on function public.financial_release_hold(uuid, text) from public, anon, authenticated;
grant execute on function public.financial_release_hold(uuid, text) to service_role;

-- ---------------------------------------------------------------------------
-- 12. Eligibility + fee engine
-- ---------------------------------------------------------------------------
create or replace function public.financial_eligibility(
  p_user_id uuid,
  p_asset_code text,
  p_country_code text,
  p_method text
)
returns jsonb
language plpgsql
stable
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_asset public.financial_assets%rowtype;
  v_cap public.country_capabilities%rowtype;
  v_kyc public.kyc_profiles%rowtype;
begin
  select * into v_asset from public.financial_assets where code = p_asset_code;
  if v_asset.code is null then
    return jsonb_build_object('eligible', false, 'reason', 'unknown_asset');
  end if;
  if not v_asset.is_enabled then
    return jsonb_build_object('eligible', false, 'reason', 'asset_disabled');
  end if;

  select * into v_cap
    from public.country_capabilities
   where country_code = upper(coalesce(p_country_code, ''))
     and asset_code = p_asset_code
     and method = p_method;

  if v_cap.country_code is null or not v_cap.is_enabled then
    return jsonb_build_object('eligible', false, 'reason', 'country_or_method_not_enabled');
  end if;

  if v_cap.kyc_required or v_asset.requires_kyc then
    select * into v_kyc from public.kyc_profiles where user_id = p_user_id;
    if v_kyc.status is distinct from 'verified' then
      return jsonb_build_object('eligible', false, 'reason', 'kyc_required');
    end if;
    if v_kyc.expires_at is not null and v_kyc.expires_at < timezone('utc', now()) then
      return jsonb_build_object('eligible', false, 'reason', 'kyc_expired');
    end if;
  end if;

  return jsonb_build_object(
    'eligible', true,
    'asset', p_asset_code,
    'method', p_method,
    'min_amount', v_cap.min_amount,
    'max_amount', v_cap.max_amount,
    'daily_limit', v_cap.daily_limit
  );
end;
$$;

revoke all on function public.financial_eligibility(uuid, text, text, text) from public, anon;
grant execute on function public.financial_eligibility(uuid, text, text, text) to authenticated, service_role;

create or replace function public.financial_compute_fee(
  p_asset_code text,
  p_kind text,
  p_amount numeric,
  p_country_code text default null,
  p_method text default null,
  p_merchant_tier text default null
)
returns numeric
language plpgsql
stable
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_rule public.fee_rules%rowtype;
  v_fee numeric(38,18) := 0;
begin
  select * into v_rule
    from public.fee_rules
   where is_active
     and kind = p_kind
     and (asset_code is null or asset_code = p_asset_code)
     and (country_code is null or country_code = upper(coalesce(p_country_code, '')))
     and (method is null or method = p_method)
     and (merchant_tier is null or merchant_tier = p_merchant_tier)
   order by (asset_code is not null) desc,
            (country_code is not null) desc,
            (method is not null) desc
   limit 1;

  if v_rule.id is null then
    return 0;
  end if;

  if v_rule.fee_type = 'flat' then
    v_fee := v_rule.fee_value;
  else
    v_fee := round(p_amount * v_rule.fee_value / 100, 18);
  end if;

  v_fee := greatest(v_fee, coalesce(v_rule.min_fee, 0));
  if v_rule.max_fee is not null then
    v_fee := least(v_fee, v_rule.max_fee);
  end if;

  return v_fee;
end;
$$;

revoke all on function public.financial_compute_fee(text, text, numeric, text, text, text) from public, anon;
grant execute on function public.financial_compute_fee(text, text, numeric, text, text, text) to authenticated, service_role;

-- ---------------------------------------------------------------------------
-- 13. Quotes
-- ---------------------------------------------------------------------------
create or replace function public.financial_quote(
  p_asset_code text,
  p_kind text,
  p_amount numeric,
  p_country_code text default null,
  p_method text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_asset public.financial_assets%rowtype;
  v_fee numeric(38,18);
  v_quote public.financial_quotes%rowtype;
begin
  if v_uid is null then
    raise exception 'Not authenticated' using errcode = '42501';
  end if;
  if p_amount is null or p_amount <= 0 then
    raise exception 'amount_must_be_positive' using errcode = '22023';
  end if;

  select * into v_asset from public.financial_assets where code = p_asset_code;
  if v_asset.code is null then
    raise exception 'unknown_asset' using errcode = '22023';
  end if;

  -- Precision guard: reject more decimals than the asset supports.
  if round(p_amount, v_asset.decimals) <> p_amount then
    raise exception 'amount_precision_exceeded: % supports % decimals', p_asset_code, v_asset.decimals
      using errcode = '22023';
  end if;

  v_fee := public.financial_compute_fee(p_asset_code, p_kind, p_amount, p_country_code, p_method);

  insert into public.financial_quotes
    (user_id, asset_code, kind, amount, fee_amount, total_amount)
  values
    (v_uid, p_asset_code, p_kind, p_amount, v_fee, p_amount + v_fee)
  returning * into v_quote;

  return jsonb_build_object(
    'quote_id', v_quote.id,
    'asset', v_quote.asset_code,
    'kind', v_quote.kind,
    'amount', v_quote.amount,
    'fee_amount', v_quote.fee_amount,
    'total_amount', v_quote.total_amount,
    'expires_at', v_quote.expires_at
  );
end;
$$;

revoke all on function public.financial_quote(text, text, numeric, text, text) from public, anon;
grant execute on function public.financial_quote(text, text, numeric, text, text) to authenticated;

-- ---------------------------------------------------------------------------
-- 14. Payment intents
-- ---------------------------------------------------------------------------
create or replace function public.financial_create_payment_intent(
  p_kind text,
  p_asset_code text,
  p_amount numeric,
  p_counterparty_id uuid default null,
  p_idempotency_key text default null,
  p_quote_id uuid default null,
  p_country_code text default null,
  p_method text default null,
  p_metadata jsonb default '{}'::jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_payload jsonb;
  v_hash text;
  v_existing public.payment_intents%rowtype;
  v_intent public.payment_intents%rowtype;
  v_quote public.financial_quotes%rowtype;
  v_fee numeric(38,18) := 0;
  v_elig jsonb;
begin
  if v_uid is null then
    raise exception 'Not authenticated' using errcode = '42501';
  end if;
  if p_idempotency_key is null or p_idempotency_key = '' then
    raise exception 'idempotency_key_required' using errcode = '22023';
  end if;
  if p_amount is null or p_amount <= 0 then
    raise exception 'amount_must_be_positive' using errcode = '22023';
  end if;

  v_payload := jsonb_build_object(
    'kind', p_kind, 'asset', p_asset_code, 'amount', p_amount,
    'counterparty', p_counterparty_id, 'quote', p_quote_id,
    'country', p_country_code, 'method', p_method
  );
  v_hash := public.financial_payload_hash(v_payload);

  select * into v_existing
    from public.payment_intents
   where user_id = v_uid and idempotency_key = p_idempotency_key;

  if v_existing.id is not null then
    if v_existing.payload_hash <> v_hash then
      raise exception 'idempotency_key_reuse_with_different_payload' using errcode = '22023';
    end if;
    return jsonb_build_object(
      'intent_id', v_existing.id, 'status', v_existing.status,
      'asset', v_existing.asset_code, 'amount', v_existing.amount,
      'fee_amount', v_existing.fee_amount, 'replayed', true
    );
  end if;

  if p_counterparty_id is not null and p_counterparty_id = v_uid then
    raise exception 'cannot_pay_self' using errcode = '22023';
  end if;

  v_elig := public.financial_eligibility(v_uid, p_asset_code, p_country_code, p_method);
  if (v_elig->>'eligible')::boolean is not true then
    raise exception 'not_eligible: %', v_elig->>'reason' using errcode = '42501';
  end if;

  if p_quote_id is not null then
    select * into v_quote from public.financial_quotes
     where id = p_quote_id and user_id = v_uid for update;
    if v_quote.id is null then
      raise exception 'unknown_quote' using errcode = '22023';
    end if;
    if v_quote.consumed then
      raise exception 'quote_already_consumed' using errcode = '22023';
    end if;
    if v_quote.expires_at < timezone('utc', now()) then
      raise exception 'quote_expired' using errcode = '22023';
    end if;
    if v_quote.asset_code <> p_asset_code or v_quote.amount <> p_amount then
      raise exception 'quote_mismatch' using errcode = '22023';
    end if;
    v_fee := v_quote.fee_amount;
    update public.financial_quotes set consumed = true where id = p_quote_id;
  else
    v_fee := public.financial_compute_fee(p_asset_code, p_kind, p_amount, p_country_code, p_method);
  end if;

  insert into public.payment_intents
    (user_id, counterparty_id, kind, asset_code, amount, fee_amount, status,
     quote_id, idempotency_key, payload_hash, metadata)
  values
    (v_uid, p_counterparty_id, p_kind, p_asset_code, p_amount, v_fee, 'created',
     p_quote_id, p_idempotency_key, v_hash, coalesce(p_metadata, '{}'::jsonb))
  returning * into v_intent;

  return jsonb_build_object(
    'intent_id', v_intent.id, 'status', v_intent.status,
    'asset', v_intent.asset_code, 'amount', v_intent.amount,
    'fee_amount', v_intent.fee_amount, 'replayed', false
  );
end;
$$;

revoke all on function public.financial_create_payment_intent(text, text, numeric, uuid, text, uuid, text, text, jsonb) from public, anon;
grant execute on function public.financial_create_payment_intent(text, text, numeric, uuid, text, uuid, text, text, jsonb) to authenticated;

-- ---------------------------------------------------------------------------
-- 15. Internal transfer: hold -> journal -> settle, all in one transaction
-- ---------------------------------------------------------------------------
create or replace function public.financial_transfer(
  p_to_user_id uuid,
  p_asset_code text,
  p_amount numeric,
  p_note text default '',
  p_idempotency_key text default null,
  p_country_code text default null,
  p_method text default 'p2p'
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_payload jsonb;
  v_hash text;
  v_existing public.payment_intents%rowtype;
  v_intent public.payment_intents%rowtype;
  v_from uuid;
  v_to uuid;
  v_fee_acct uuid;
  v_hold uuid;
  v_journal uuid;
  v_fee numeric(38,18);
  v_elig jsonb;
  v_asset public.financial_assets%rowtype;
begin
  if v_uid is null then
    raise exception 'Not authenticated' using errcode = '42501';
  end if;
  if p_idempotency_key is null or p_idempotency_key = '' then
    raise exception 'idempotency_key_required' using errcode = '22023';
  end if;
  if p_to_user_id is null then
    raise exception 'recipient_required' using errcode = '22023';
  end if;
  if p_to_user_id = v_uid then
    raise exception 'cannot_transfer_to_self' using errcode = '22023';
  end if;
  if p_amount is null or p_amount <= 0 then
    raise exception 'amount_must_be_positive' using errcode = '22023';
  end if;

  select * into v_asset from public.financial_assets where code = p_asset_code;
  if v_asset.code is null then
    raise exception 'unknown_asset' using errcode = '22023';
  end if;
  if round(p_amount, v_asset.decimals) <> p_amount then
    raise exception 'amount_precision_exceeded' using errcode = '22023';
  end if;
  if v_asset.min_amount > 0 and p_amount < v_asset.min_amount then
    raise exception 'below_minimum_amount' using errcode = '22023';
  end if;
  if v_asset.max_amount is not null and p_amount > v_asset.max_amount then
    raise exception 'above_maximum_amount' using errcode = '22023';
  end if;

  v_payload := jsonb_build_object(
    'kind','transfer','asset',p_asset_code,'amount',p_amount,
    'to',p_to_user_id,'note',coalesce(p_note,''),'country',p_country_code,'method',p_method
  );
  v_hash := public.financial_payload_hash(v_payload);

  select * into v_existing
    from public.payment_intents
   where user_id = v_uid and idempotency_key = p_idempotency_key;

  if v_existing.id is not null then
    if v_existing.payload_hash <> v_hash then
      raise exception 'idempotency_key_reuse_with_different_payload' using errcode = '22023';
    end if;
    return jsonb_build_object(
      'intent_id', v_existing.id, 'status', v_existing.status,
      'journal_id', v_existing.journal_id, 'replayed', true,
      'asset', v_existing.asset_code, 'amount', v_existing.amount
    );
  end if;

  v_elig := public.financial_eligibility(v_uid, p_asset_code, p_country_code, p_method);
  if (v_elig->>'eligible')::boolean is not true then
    raise exception 'not_eligible: %', v_elig->>'reason' using errcode = '42501';
  end if;

  if to_regclass('public.blocked_users') is not null then
    if exists (
      select 1 from public.blocked_users
       where (blocker_id = v_uid and blocked_id = p_to_user_id)
          or (blocker_id = p_to_user_id and blocked_id = v_uid)
    ) then
      raise exception 'recipient_unavailable' using errcode = '42501';
    end if;
  end if;

  if to_regclass('public.users') is not null then
    if not exists (select 1 from public.users where id = p_to_user_id) then
      raise exception 'recipient_not_found' using errcode = '22023';
    end if;
  end if;

  v_from := public.financial_ensure_user_account(v_uid, p_asset_code);
  v_to := public.financial_ensure_user_account(p_to_user_id, p_asset_code);
  v_fee := public.financial_compute_fee(p_asset_code, 'transfer', p_amount, p_country_code, p_method);

  insert into public.payment_intents
    (user_id, counterparty_id, kind, asset_code, amount, fee_amount, status,
     idempotency_key, payload_hash, metadata)
  values
    (v_uid, p_to_user_id, 'transfer', p_asset_code, p_amount, v_fee, 'authorized',
     p_idempotency_key, v_hash, jsonb_build_object('note', coalesce(p_note,''), 'method', p_method))
  returning * into v_intent;

  -- Reserve the full debit (amount + fee) before touching the ledger. The hold
  -- is converted to 'captured' immediately before posting: the journal debit is
  -- the settlement, and the whole function is one transaction, so a failure
  -- rolls the hold back too.
  v_hold := public.financial_place_hold(v_from, p_amount + v_fee, v_intent.id, p_idempotency_key);
  update public.financial_accounts set held = greatest(held - (p_amount + v_fee), 0)
   where id = v_from;
  update public.financial_holds set status = 'captured' where id = v_hold;

  if v_fee > 0 then
    v_fee_acct := public.financial_internal_account('fee', p_asset_code);
    v_journal := public.financial_post_journal(
      'transfer', p_asset_code,
      jsonb_build_array(
        jsonb_build_object('account_id', v_from, 'direction', 'debit', 'amount', p_amount + v_fee),
        jsonb_build_object('account_id', v_to,   'direction', 'credit', 'amount', p_amount),
        jsonb_build_object('account_id', v_fee_acct, 'direction', 'credit', 'amount', v_fee)
      ),
      p_idempotency_key, v_hash, null, v_intent.id, null,
      jsonb_build_object('note', coalesce(p_note,''))
    );
  else
    v_journal := public.financial_post_journal(
      'transfer', p_asset_code,
      jsonb_build_array(
        jsonb_build_object('account_id', v_from, 'direction', 'debit', 'amount', p_amount),
        jsonb_build_object('account_id', v_to,   'direction', 'credit', 'amount', p_amount)
      ),
      p_idempotency_key, v_hash, null, v_intent.id, null,
      jsonb_build_object('note', coalesce(p_note,''))
    );
  end if;

  update public.payment_intents
     set status = 'settled', hold_id = v_hold, journal_id = v_journal
   where id = v_intent.id;

  return jsonb_build_object(
    'intent_id', v_intent.id, 'status', 'settled', 'journal_id', v_journal,
    'asset', p_asset_code, 'amount', p_amount, 'fee_amount', v_fee, 'replayed', false
  );
end;
$$;

revoke all on function public.financial_transfer(uuid, text, numeric, text, text, text, text) from public, anon;
grant execute on function public.financial_transfer(uuid, text, numeric, text, text, text, text) to authenticated;

-- ---------------------------------------------------------------------------
-- 16. Settlement from a verified provider event (service_role only)
-- ---------------------------------------------------------------------------
create or replace function public.financial_settle_payment_intent(
  p_intent_id uuid,
  p_provider_event_id uuid default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_intent public.payment_intents%rowtype;
  v_event public.provider_events%rowtype;
  v_account uuid;
  v_suspense uuid;
  v_journal uuid;
begin
  select * into v_intent from public.payment_intents where id = p_intent_id for update;
  if v_intent.id is null then
    raise exception 'unknown_payment_intent' using errcode = '22023';
  end if;

  if v_intent.status = 'settled' then
    return jsonb_build_object('intent_id', v_intent.id, 'status', 'settled', 'replayed', true);
  end if;
  if v_intent.status not in ('created','quoted','authorized','pending_settlement') then
    raise exception 'intent_not_settleable: %', v_intent.status using errcode = '22023';
  end if;

  if p_provider_event_id is not null then
    select * into v_event from public.provider_events where id = p_provider_event_id for update;
    if v_event.id is null then
      raise exception 'unknown_provider_event' using errcode = '22023';
    end if;
    if not v_event.signature_valid then
      raise exception 'provider_event_signature_invalid' using errcode = '42501';
    end if;
    if v_event.amount is not null and v_event.amount <> v_intent.amount then
      raise exception 'provider_amount_mismatch: event % vs intent %', v_event.amount, v_intent.amount
        using errcode = '22023';
    end if;
    if v_event.asset_code is not null and v_event.asset_code <> v_intent.asset_code then
      raise exception 'provider_asset_mismatch' using errcode = '22023';
    end if;
    if v_event.processed then
      return jsonb_build_object('intent_id', v_intent.id, 'status', v_intent.status, 'replayed', true);
    end if;
  end if;

  v_account := public.financial_ensure_user_account(v_intent.user_id, v_intent.asset_code);
  v_suspense := public.financial_internal_account('suspense', v_intent.asset_code);

  if v_intent.kind = 'deposit' then
    v_journal := public.financial_post_journal(
      'deposit', v_intent.asset_code,
      jsonb_build_array(
        jsonb_build_object('account_id', v_suspense, 'direction', 'debit', 'amount', v_intent.amount),
        jsonb_build_object('account_id', v_account,  'direction', 'credit', 'amount', v_intent.amount)
      ),
      'settle:' || v_intent.id::text, null, v_intent.provider_ref, v_intent.id
    );
  elsif v_intent.kind = 'withdrawal' then
    v_journal := public.financial_post_journal(
      'withdrawal', v_intent.asset_code,
      jsonb_build_array(
        jsonb_build_object('account_id', v_account,  'direction', 'debit', 'amount', v_intent.amount + v_intent.fee_amount),
        jsonb_build_object('account_id', v_suspense, 'direction', 'credit', 'amount', v_intent.amount + v_intent.fee_amount)
      ),
      'settle:' || v_intent.id::text, null, v_intent.provider_ref, v_intent.id
    );
  else
    raise exception 'unsupported_settlement_kind: %', v_intent.kind using errcode = '22023';
  end if;

  update public.payment_intents set status = 'settled', journal_id = v_journal where id = v_intent.id;
  if p_provider_event_id is not null then
    update public.provider_events set processed = true, payment_intent_id = v_intent.id
     where id = p_provider_event_id;
  end if;

  return jsonb_build_object('intent_id', v_intent.id, 'status', 'settled', 'journal_id', v_journal, 'replayed', false);
end;
$$;

revoke all on function public.financial_settle_payment_intent(uuid, uuid) from public, anon, authenticated;
grant execute on function public.financial_settle_payment_intent(uuid, uuid) to service_role;

-- ---------------------------------------------------------------------------
-- 17. Refund / reversal (compensating entries only)
-- ---------------------------------------------------------------------------
create or replace function public.financial_refund(
  p_intent_id uuid,
  p_amount numeric default null,
  p_reason text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_intent public.payment_intents%rowtype;
  v_original public.financial_journals%rowtype;
  v_amount numeric(38,18);
  v_journal uuid;
  v_refund_id uuid;
begin
  select * into v_intent from public.payment_intents where id = p_intent_id for update;
  if v_intent.id is null then
    raise exception 'unknown_payment_intent' using errcode = '22023';
  end if;
  if v_intent.status <> 'settled' then
    raise exception 'intent_not_refundable: %', v_intent.status using errcode = '22023';
  end if;

  select * into v_original from public.financial_journals where id = v_intent.journal_id;
  if v_original.id is null then
    raise exception 'original_journal_missing' using errcode = '22023';
  end if;

  v_amount := coalesce(p_amount, v_intent.amount);
  if v_amount <= 0 or v_amount > v_intent.amount then
    raise exception 'invalid_refund_amount' using errcode = '22023';
  end if;

  -- Proportional reversal of a multi-entry journal can leave a rounding
  -- remainder; require a full reversal in that case rather than post an
  -- unbalanced journal.
  if v_amount <> v_intent.amount
     and (select count(*) from public.financial_entries where journal_id = v_original.id) > 2 then
    raise exception 'partial_refund_unsupported_for_multi_entry_journal' using errcode = '22023';
  end if;

  -- Reverse the original entries proportionally (full reversal when equal).
  v_journal := public.financial_post_journal(
    'refund', v_intent.asset_code,
    (
      select jsonb_agg(jsonb_build_object(
               'account_id', e.account_id,
               'direction', case when e.direction = 'debit' then 'credit' else 'debit' end,
               'amount', case when v_amount = v_intent.amount then e.amount
                              else round(e.amount * v_amount / v_intent.amount, 18) end
             ))
        from public.financial_entries e
       where e.journal_id = v_original.id
    ),
    'refund:' || v_intent.id::text || ':' || v_amount::text,
    null, coalesce(p_reason, 'refund'), v_intent.id, v_original.id,
    jsonb_build_object('reason', p_reason)
  );

  update public.payment_intents set status = 'reversed' where id = v_intent.id;

  insert into public.refunds_disputes
    (payment_intent_id, opened_by, kind, amount, status, reason, journal_id)
  values
    (v_intent.id, auth.uid(), 'refund', v_amount, 'refunded', p_reason, v_journal)
  returning id into v_refund_id;

  return jsonb_build_object(
    'refund_id', v_refund_id, 'intent_id', v_intent.id,
    'journal_id', v_journal, 'amount', v_amount, 'status', 'refunded'
  );
end;
$$;

revoke all on function public.financial_refund(uuid, numeric, text) from public, anon;
grant execute on function public.financial_refund(uuid, numeric, text) to service_role;

-- ---------------------------------------------------------------------------
-- 18. Provider event ingestion (signature flag + replay dedupe)
-- ---------------------------------------------------------------------------
create or replace function public.financial_ingest_provider_event(
  p_provider_id text,
  p_event_id text,
  p_event_type text,
  p_payload jsonb,
  p_signature_valid boolean,
  p_amount numeric default null,
  p_asset_code text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_catalog, pg_temp
as $$
declare
  v_event public.provider_events%rowtype;
begin
  if not coalesce(p_signature_valid, false) then
    -- Persist the rejected delivery for audit, then return a rejection result
    -- instead of raising: raising would roll the audit row back with the
    -- surrounding subtransaction, losing the forensic trail.
    insert into public.provider_events
      (provider_id, event_id, event_type, amount, asset_code, signature_valid, processed, processing_note, payload)
    values
      (p_provider_id, p_event_id, p_event_type, p_amount, p_asset_code, false, false,
       'rejected: invalid signature', coalesce(p_payload, '{}'::jsonb))
    on conflict (provider_id, event_id) do nothing;

    select * into v_event from public.provider_events
     where provider_id = p_provider_id and event_id = p_event_id;

    return jsonb_build_object(
      'event_id', v_event.id, 'accepted', false,
      'reason', 'invalid_signature', 'duplicate', false);
  end if;

  insert into public.provider_events
    (provider_id, event_id, event_type, amount, asset_code, signature_valid, payload)
  values
    (p_provider_id, p_event_id, p_event_type, p_amount, p_asset_code, true, coalesce(p_payload, '{}'::jsonb))
  on conflict (provider_id, event_id) do update
    set processing_note = 'duplicate delivery ignored'
  returning * into v_event;

  return jsonb_build_object(
    'event_id', v_event.id, 'accepted', true, 'duplicate', v_event.processed);
end;
$$;

revoke all on function public.financial_ingest_provider_event(text, text, text, jsonb, boolean, numeric, text) from public, anon, authenticated;
grant execute on function public.financial_ingest_provider_event(text, text, text, jsonb, boolean, numeric, text) to service_role;

-- ---------------------------------------------------------------------------
-- 19. Read models for the Android client
-- ---------------------------------------------------------------------------
create or replace view public.financial_account_summary
with (security_invoker = true)
as
select
  a.id                as account_id,
  a.owner_user_id     as user_id,
  a.asset_code,
  fa.kind             as asset_kind,
  fa.symbol,
  fa.decimals,
  fa.network,
  a.balance,
  a.held,
  (a.balance - a.held) as available,
  a.status,
  a.updated_at
from public.financial_accounts a
join public.financial_assets fa on fa.code = a.asset_code
where a.account_type = 'user';

grant select on public.financial_account_summary to authenticated;

create or replace view public.financial_ledger_view
with (security_invoker = true)
as
select
  j.id            as journal_id,
  j.kind,
  j.asset_code,
  j.amount,
  j.reference,
  j.payment_intent_id,
  j.created_at,
  e.account_id,
  a.owner_user_id as user_id,
  e.direction,
  e.amount        as entry_amount
from public.financial_journals j
join public.financial_entries e on e.journal_id = j.id
join public.financial_accounts a on a.id = e.account_id;

grant select on public.financial_ledger_view to authenticated;

-- ---------------------------------------------------------------------------
-- 20. Integrity check helper (used by reconciliation and tests)
-- ---------------------------------------------------------------------------
create or replace function public.financial_check_integrity()
returns table (check_name text, ok boolean, detail text)
language plpgsql
stable
security definer
set search_path = public, pg_catalog, pg_temp
as $$
begin
  return query
  select 'journals_balanced'::text,
         not exists (
           select 1 from public.financial_journals j
            where (select coalesce(sum(case when direction='debit' then amount else 0 end),0)
                     from public.financial_entries e where e.journal_id = j.id)
               <> (select coalesce(sum(case when direction='credit' then amount else 0 end),0)
                     from public.financial_entries e where e.journal_id = j.id)
         ),
         'every journal must have debits = credits per asset';

  return query
  select 'cached_balances_match_entries'::text,
         not exists (
           select 1
             from public.financial_accounts a
            where a.balance <> (
              select coalesce(sum(case when e.direction='credit' then e.amount else -e.amount end),0)
                from public.financial_entries e where e.account_id = a.id
            )
         ),
         'financial_accounts.balance must equal the sum of its entries';

  return query
  select 'holds_within_balance'::text,
         not exists (select 1 from public.financial_accounts
                      where held > balance
                        and account_type in ('user','merchant')),
         'held funds can never exceed the account balance';
end;
$$;

revoke all on function public.financial_check_integrity() from public, anon;
grant execute on function public.financial_check_integrity() to authenticated, service_role;
