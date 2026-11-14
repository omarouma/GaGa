-- Adversarial + failure-path tests for the GaGa financial ledger.
-- Every assertion must print PASS. Any FAIL raises and aborts the run.

\set ON_ERROR_STOP on
set client_min_messages to notice;

-- ---------------------------------------------------------------------------
-- Fixtures (run as the harness superuser)
-- ---------------------------------------------------------------------------
insert into auth.users (id, email) values
  ('11111111-1111-1111-1111-111111111111', 'a@example.test'),
  ('22222222-2222-2222-2222-222222222222', 'b@example.test'),
  ('33333333-3333-3333-3333-333333333333', 'c@example.test')
on conflict (id) do nothing;

insert into public.users (id, email) values
  ('11111111-1111-1111-1111-111111111111', 'a@example.test'),
  ('22222222-2222-2222-2222-222222222222', 'b@example.test'),
  ('33333333-3333-3333-3333-333333333333', 'c@example.test')
on conflict (id) do nothing;

-- T01 — deny by default ------------------------------------------------------
do $t$
declare v_disabled int;
begin
  select count(*) into v_disabled from public.financial_assets where not is_enabled;
  perform test_helpers.expect_true(v_disabled = 4, 'T01 all four assets disabled by default');
  perform test_helpers.expect_true(
    (select count(*) from public.country_capabilities) = 0,
    'T01b no country capability rows pre-seeded');
end $t$;

-- T02 — real-money transfer blocked while the asset is disabled --------------
do $t$
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform test_helpers.expect_error(
    $$select public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',10,'x','k-disabled','US','p2p')$$,
    'T02 transfer blocked when asset disabled', 'asset_disabled');
  perform test_helpers.reset_role();
end $t$;

-- Enable USD for US/p2p and US/bank, verify KYC for A and B.
update public.financial_assets set is_enabled = true where code = 'USD';
insert into public.country_capabilities (country_code, asset_code, method, is_enabled, kyc_required, min_amount, max_amount)
values ('US','USD','p2p', true, true, 0.01, 100000),
       ('US','USD','bank', true, true, 1, 100000)
on conflict do nothing;
insert into public.kyc_profiles (user_id, status, level, country_code, verified_at)
values ('11111111-1111-1111-1111-111111111111','verified',2,'US', now()),
       ('22222222-2222-2222-2222-222222222222','verified',2,'US', now())
on conflict (user_id) do update set status = excluded.status;
insert into public.fee_rules (asset_code, kind, fee_type, fee_value, min_fee, max_fee)
values ('USD','transfer','percent',1,0,5);

-- T03 — deposit settles through a verified provider event --------------------
do $t$
declare v_intent uuid; v_event uuid; v_res jsonb;
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  v_res := public.financial_create_payment_intent('deposit','USD',1000,null,'dep-1',null,'US','bank');
  v_intent := (v_res->>'intent_id')::uuid;
  perform test_helpers.expect_true(v_intent is not null, 'T03 deposit intent created');

  perform test_helpers.act_as_service();
  v_event := (public.financial_ingest_provider_event('sim','evt-dep-1','deposit.succeeded','{}'::jsonb,true,1000,'USD')->>'event_id')::uuid;
  perform public.financial_settle_payment_intent(v_intent, v_event);

  perform test_helpers.reset_role();
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts
      where owner_user_id = '11111111-1111-1111-1111-111111111111' and asset_code = 'USD') = 1000,
    'T03b deposit credited exactly 1000 USD');
end $t$;

-- T04 — transfer posts a balanced 3-entry journal with a fee -----------------
do $t$
declare v_res jsonb; v_journal uuid;
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  v_res := public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',100,'lunch','k-1','US','p2p');
  v_journal := (v_res->>'journal_id')::uuid;
  -- Cross-account assertions must run as the harness superuser; as the
  -- authenticated sender, RLS correctly hides other users' accounts.
  perform test_helpers.reset_role();

  perform test_helpers.expect_true((v_res->>'status') = 'settled', 'T04 transfer settled');
  perform test_helpers.expect_true((v_res->>'fee_amount')::numeric = 1, 'T04b 1% fee computed (1.00)');
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where owner_user_id = '11111111-1111-1111-1111-111111111111' and asset_code='USD') = 899,
    'T04c sender debited 101 (amount + fee)');
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where owner_user_id = '22222222-2222-2222-2222-222222222222' and asset_code='USD') = 100,
    'T04d recipient credited 100');
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where account_type='fee' and asset_code='USD') = 1,
    'T04e fee account credited 1');
  perform test_helpers.expect_true(
    (select sum(case when direction='debit' then amount else -amount end) from public.financial_entries where journal_id = v_journal) = 0,
    'T04f journal nets to zero');
  perform test_helpers.expect_true(
    (select held from public.financial_accounts where owner_user_id = '11111111-1111-1111-1111-111111111111' and asset_code='USD') = 0,
    'T04g hold released after settlement');
  perform test_helpers.reset_role();
end $t$;

-- T05 — idempotent replay returns the same operation, no second debit --------
do $t$
declare v_res jsonb;
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  v_res := public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',100,'lunch','k-1','US','p2p');
  perform test_helpers.expect_true((v_res->>'replayed')::boolean, 'T05 replay flagged');
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where owner_user_id='11111111-1111-1111-1111-111111111111' and asset_code='USD') = 899,
    'T05b replay did not debit again');
  perform test_helpers.reset_role();
end $t$;

-- T06 — same idempotency key, different payload is rejected ------------------
do $t$
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform test_helpers.expect_error(
    $$select public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',200,'different','k-1','US','p2p')$$,
    'T06 key reuse with different payload rejected', 'idempotency_key_reuse_with_different_payload');
  perform test_helpers.reset_role();
end $t$;

-- T07 — insufficient balance rejected, no journal ----------------------------
do $t$
declare v_before int;
begin
  select count(*) into v_before from public.financial_journals;
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform test_helpers.expect_error(
    $$select public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',5000,'too much','k-broke','US','p2p')$$,
    'T07 over-balance transfer rejected', 'insufficient_available_funds');
  perform test_helpers.reset_role();
  perform test_helpers.expect_true(
    (select count(*) from public.financial_journals) = v_before,
    'T07b rejected transfer posted no journal');
end $t$;

-- T08 — sequential double-spend of the same funds ----------------------------
do $t$
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',800,'first','k-spend-1','US','p2p');
  perform test_helpers.expect_error(
    $$select public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',800,'second','k-spend-2','US','p2p')$$,
    'T08 second spend of held/consumed funds rejected', 'insufficient_available_funds');
  perform test_helpers.reset_role();
end $t$;

-- T09 — unbalanced journal rejected -----------------------------------------
do $t$
declare v_a uuid; v_b uuid;
begin
  select id into v_a from public.financial_accounts where owner_user_id='11111111-1111-1111-1111-111111111111' and asset_code='USD';
  select id into v_b from public.financial_accounts where owner_user_id='22222222-2222-2222-2222-222222222222' and asset_code='USD';
  perform test_helpers.act_as_service();
  perform test_helpers.expect_error(
    format($$select public.financial_post_journal('adjustment','USD','[{"account_id":"%s","direction":"debit","amount":10},{"account_id":"%s","direction":"credit","amount":9}]'::jsonb)$$, v_a, v_b),
    'T09 unbalanced journal rejected', 'unbalanced_journal');
  perform test_helpers.reset_role();
end $t$;

-- T10 — cross-asset journal rejected ----------------------------------------
do $t$
declare v_a uuid; v_usdt uuid;
begin
  select id into v_a from public.financial_accounts where owner_user_id='11111111-1111-1111-1111-111111111111' and asset_code='USD';
  perform test_helpers.act_as_service();
  v_usdt := public.financial_ensure_user_account('22222222-2222-2222-2222-222222222222','USDT');
  perform test_helpers.expect_error(
    format($$select public.financial_post_journal('adjustment','USD','[{"account_id":"%s","direction":"debit","amount":1},{"account_id":"%s","direction":"credit","amount":1}]'::jsonb)$$, v_a, v_usdt),
    'T10 journal mixing USD and USDT rejected', 'asset_mismatch');
  perform test_helpers.reset_role();
end $t$;

-- T11 — precision guards -----------------------------------------------------
do $t$
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform test_helpers.expect_error(
    $$select public.financial_quote('USD','transfer',1.001,'US','p2p')$$,
    'T11 USD rejects 3 decimals', 'amount_precision_exceeded');
  perform test_helpers.expect_error(
    $$select public.financial_quote('USDT','transfer',0.0000001,'US','p2p')$$,
    'T11b USDT rejects 7 decimals', 'amount_precision_exceeded');
  perform test_helpers.expect_true(
    (public.financial_quote('USDT','transfer',0.000001,'US','p2p')->>'amount')::numeric = 0.000001,
    'T11c USDT accepts 6 decimals');
  perform test_helpers.reset_role();
end $t$;

-- T12 — journals and entries are append-only --------------------------------
do $t$
begin
  perform test_helpers.expect_error(
    $$update public.financial_journals set amount = 1 where true$$,
    'T12 journal update rejected', 'append_only_violation');
  perform test_helpers.expect_error(
    $$delete from public.financial_entries where true$$,
    'T12b entry delete rejected', 'append_only_violation');
end $t$;

-- T13 — full refund posts compensating entries ------------------------------
do $t$
declare v_intent uuid; v_res jsonb; v_a0 numeric; v_b0 numeric; v_f0 numeric;
begin
  select id into v_intent from public.payment_intents where idempotency_key = 'k-1';
  select balance into v_a0 from public.financial_accounts where owner_user_id='11111111-1111-1111-1111-111111111111' and asset_code='USD';
  select balance into v_b0 from public.financial_accounts where owner_user_id='22222222-2222-2222-2222-222222222222' and asset_code='USD';
  select balance into v_f0 from public.financial_accounts where account_type='fee' and asset_code='USD';
  perform test_helpers.act_as_service();
  v_res := public.financial_refund(v_intent, null, 'customer request');
  perform test_helpers.expect_true((v_res->>'status') = 'refunded', 'T13 refund recorded');
  perform test_helpers.reset_role();
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where owner_user_id='11111111-1111-1111-1111-111111111111' and asset_code='USD') = v_a0 + 101,
    'T13b sender credited back amount + fee (101)');
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where owner_user_id='22222222-2222-2222-2222-222222222222' and asset_code='USD') = v_b0 - 100,
    'T13c recipient debited back 100');
  perform test_helpers.expect_true(
    (select balance from public.financial_accounts where account_type='fee' and asset_code='USD') = v_f0 - 1,
    'T13d fee account debited back 1');
end $t$;

-- T14 — partial refund of a multi-entry journal rejected --------------------
do $t$
declare v_intent uuid;
begin
  select id into v_intent from public.payment_intents where idempotency_key = 'k-spend-1';
  perform test_helpers.act_as_service();
  perform test_helpers.expect_error(
    format($$select public.financial_refund('%s', 10, 'partial')$$, v_intent),
    'T14 partial refund of 3-entry journal rejected', 'partial_refund_unsupported_for_multi_entry_journal');
  perform test_helpers.reset_role();
end $t$;

-- T15 — invalid webhook signature rejected and recorded --------------------
do $t$
declare v_res jsonb;
begin
  perform test_helpers.act_as_service();
  v_res := public.financial_ingest_provider_event('sim','evt-bad','deposit.succeeded','{}'::jsonb,false,10,'USD');
  perform test_helpers.expect_true(
    (v_res->>'accepted')::boolean is false and (v_res->>'reason') = 'invalid_signature',
    'T15 invalid signature rejected');
  perform test_helpers.reset_role();
  perform test_helpers.expect_true(
    (select not signature_valid and not processed from public.provider_events where provider_id='sim' and event_id='evt-bad'),
    'T15b rejected event persisted for audit');
end $t$;

-- T16 — duplicate provider delivery deduplicated ---------------------------
do $t$
begin
  perform test_helpers.act_as_service();
  perform public.financial_ingest_provider_event('sim','evt-dep-1','deposit.succeeded','{}'::jsonb,true,1000,'USD');
  perform test_helpers.reset_role();
  perform test_helpers.expect_true(
    (select count(*) from public.provider_events where provider_id='sim' and event_id='evt-dep-1') = 1,
    'T16 duplicate webhook stored once');
end $t$;

-- T17 — provider amount mismatch blocks settlement ------------------------
do $t$
declare v_intent uuid; v_event uuid;
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  v_intent := (public.financial_create_payment_intent('deposit','USD',50,null,'dep-mismatch',null,'US','bank')->>'intent_id')::uuid;
  perform test_helpers.act_as_service();
  v_event := (public.financial_ingest_provider_event('sim','evt-mismatch','deposit.succeeded','{}'::jsonb,true,500,'USD')->>'event_id')::uuid;
  perform test_helpers.expect_error(
    format($$select public.financial_settle_payment_intent('%s','%s')$$, v_intent, v_event),
    'T17 amount mismatch blocks settlement', 'provider_amount_mismatch');
  perform test_helpers.reset_role();
end $t$;

-- T18 — unsupported country denied ---------------------------------------
do $t$
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform test_helpers.expect_error(
    $$select public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',10,'x','k-bd','BD','p2p')$$,
    'T18 unsupported country denied', 'country_or_method_not_enabled');
  perform test_helpers.reset_role();
end $t$;

-- T19 — expired KYC blocks restricted operations -------------------------
do $t$
begin
  insert into public.kyc_profiles (user_id, status, level, country_code, verified_at, expires_at)
  values ('33333333-3333-3333-3333-333333333333','verified',2,'US', now() - interval '400 days', now() - interval '1 day')
  on conflict (user_id) do update set status='verified', expires_at = now() - interval '1 day';

  perform test_helpers.act_as('33333333-3333-3333-3333-333333333333');
  perform test_helpers.expect_error(
    $$select public.financial_transfer('22222222-2222-2222-2222-222222222222','USD',10,'x','k-kyc','US','p2p')$$,
    'T19 expired KYC blocked', 'kyc_expired');
  perform test_helpers.reset_role();
end $t$;

-- T20 — clients cannot write financial tables directly -------------------
do $t$
begin
  perform test_helpers.act_as('11111111-1111-1111-1111-111111111111');
  perform test_helpers.expect_error(
    $$insert into public.financial_accounts (owner_user_id, account_type, asset_code, balance)
      values ('11111111-1111-1111-1111-111111111111','user','USD',999999)$$,
    'T20 direct account insert denied', 'permission denied');
  perform test_helpers.expect_error(
    $$update public.financial_accounts set balance = 999999 where true$$,
    'T20b direct balance update denied', 'permission denied');
  perform test_helpers.expect_error(
    $$select public.financial_post_journal('adjustment','USD','[]'::jsonb)$$,
    'T20c post_journal not callable by clients', 'permission denied');
  perform test_helpers.reset_role();
end $t$;

-- T21 — users cannot read another user's account -------------------------
do $t$
declare v_visible int;
begin
  perform test_helpers.act_as('22222222-2222-2222-2222-222222222222');
  select count(*) into v_visible from public.financial_accounts
   where owner_user_id = '11111111-1111-1111-1111-111111111111';
  perform test_helpers.expect_true(v_visible = 0, 'T21 cross-user account read blocked by RLS');
  perform test_helpers.reset_role();
end $t$;

-- T22 — ledger integrity checks all pass --------------------------------
do $t$
declare r record;
begin
  for r in select * from public.financial_check_integrity() loop
    perform test_helpers.expect_true(r.ok, 'T22 integrity: ' || r.check_name);
  end loop;
end $t$;

-- T23 — fee revenue is separately accounted ----------------------------
do $t$
declare v_fee uuid; v_cached numeric; v_ledger numeric;
begin
  select id, balance into v_fee, v_cached
    from public.financial_accounts where account_type='fee' and asset_code='USD';
  select coalesce(sum(case when direction='credit' then amount else -amount end), 0)
    into v_ledger
    from public.financial_entries where account_id = v_fee;
  perform test_helpers.expect_true(
    v_cached = v_ledger,
    'T23 fee account matches its ledger entries');
  perform test_helpers.expect_true(
    v_cached = 5,
    'T23b net fee revenue is 5 (1 + 5 - 1 refunded)');
end $t$;

-- Final snapshot -------------------------------------------------------
\echo '=== ACCOUNT BALANCES ==='
select owner_user_id, account_type, asset_code, balance, held
  from public.financial_accounts order by account_type, owner_user_id;

\echo '=== JOURNALS ==='
select j.kind, j.asset_code, j.amount, count(e.id) as entries
  from public.financial_journals j join public.financial_entries e on e.journal_id = j.id
 group by j.id, j.kind, j.asset_code, j.amount order by j.created_at;
