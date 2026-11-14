# GaGa Wallet — Financial Foundation

Status: **implemented (Stage 0–1 groundwork)**, real-money capabilities **disabled by default**.

This document describes the double-entry financial core introduced by
`supabase/migrations/20261115090000_financial_ledger_foundation.sql` and how it
maps to the *GaGa Wallet Final Implementation Roadmap*. It is the reference for
engineers, reviewers and auditors working on PR 01 ("Financial Foundation"),
PR 02 ("Ledger & Holds") and the data model behind PR 03 ("Payment Intents").

> The legacy GaGa Coins wallet (`public.wallets`, `public.wallet_transactions`,
> `wallet_transfer`, `wallet_spend_coins`, `wallet_convert`, …) is **untouched**
> and continues to work exactly as before. The new `financial_*` domain is
> additive and coexists with it.

---

## 1. Non-negotiable rules (enforced in code, not convention)

1. **No client-side balance mutation.** `anon` and `authenticated` have `select`
   only on the financial tables. Every balance change goes through
   `financial_post_journal`, which is executable by `service_role` alone.
2. **No fake deposits or withdrawals.** A deposit/withdrawal only settles from a
   verified provider event (`financial_settle_payment_intent`), and only after
   signature validity, amount and asset are matched.
3. **No private keys in the app or the ordinary database.** The schema stores
   provider references (`provider_id`, `provider_ref`) only — never key material.
4. **A payment is complete only after verified settlement + ledger posting.**
   `payment_intents.status` moves `created → quoted → authorized →
   pending_settlement → settled`, and `settled` is only set after the journal is
   posted.
5. **Deny by default.** Every asset ships `is_enabled = false`; there are **zero**
   `country_capabilities` rows; `wallet_feature_flags.real_money_p2p` stays
   `false`. Nothing becomes spendable without an explicit operator + legal
   decision.

---

## 2. Data model

### 2.1 Assets — `financial_assets`
| code | kind | network | decimals | enabled by default |
|------|------|---------|----------|--------------------|
| USD  | fiat | — | 2 | **no** |
| USDT | crypto | tron | 6 | **no** |
| USDC | crypto | ethereum | 6 | **no** |
| GGC  | internal (GaGa Coins) | — | 0 | **no** |

Each asset is accounted **separately**. A journal is bound to exactly one
`asset_code`; mixing assets in a single journal raises `asset_mismatch`. USD is
never netted against USDT/USDC. GaGa Coins remain an internal, non-redeemable
unit and must never be presented as cash.

### 2.2 Accounts — `financial_accounts`
Account types: `user`, `merchant`, `provider`, `internal`, `fee`, `suspense`.

- `balance` and `held` are **cached** values maintained only inside
  `financial_post_journal` / hold functions under a row lock. The authoritative
  balance is always re-derivable from `financial_entries`.
- Customer-facing accounts (`user`, `merchant`) can never be overdrawn
  (`insufficient_funds`) and must satisfy `held <= balance`.
- Contra/receivable accounts (`provider`, `internal`, `fee`, `suspense`) may
  legitimately carry a negative balance — e.g. a deposit debits `suspense`
  before provider cash is swept in.
- Unique indexes guarantee one `user` account per `(owner, asset)` and one
  singleton internal account per `(type, asset)`.

### 2.3 Journals & entries — `financial_journals` / `financial_entries`
- Immutable: `before update or delete` triggers raise `append_only_violation`.
  Corrections are made with **compensating journals** only.
- `financial_post_journal` validates: asset exists, ≥ 2 entries, direction ∈
  {debit, credit}, amount > 0, **debits = credits** (`unbalanced_journal`),
  account active and same asset, and customer non-negative balance.
- Accounts are locked in `order by id for update` to avoid deadlocks.
- Idempotency is enforced at journal level too: `idempotency_key` is unique and
  a replay with a different `payload_hash` is rejected.

### 2.4 Holds — `financial_holds`
Reserve funds without moving them (`active → captured | released | expired`,
default 15-minute expiry). `financial_place_hold` checks *available* funds
(`balance - held`) and is `service_role` only. In `financial_transfer` the hold
is captured in the same transaction as the journal posting.

### 2.5 Payment intents — `payment_intents`
Kinds: `transfer`, `deposit`, `withdrawal`, `merchant_payment`, `refund`.
Status machine: `created → quoted → authorized → pending_settlement → settled`,
with terminal `failed`, `expired`, `reversed`.

`idempotency_key` is `not null` and `payload_hash` is bound at creation:
- same key + same payload → replay of the original result (`replayed: true`)
- same key + different payload → `idempotency_key_reuse_with_different_payload`

### 2.6 Quotes, fees, capabilities, KYC
- `financial_quotes` — short-lived (60 s) price/fee locks, precision-guarded
  against the asset's decimals.
- `fee_rules` — most-specific-rule-wins, flat or percent, clamped by
  `min_fee`/`max_fee`, optional merchant tier.
- `country_capabilities` — the **deny-by-default** country × asset × method
  matrix (`is_enabled = false` unless explicitly approved). This is the control
  point for jurisdictions such as **Bangladesh**: virtual-asset
  transfer/exchange/trading/deposit/withdrawal must stay disabled until counsel
  confirms the legal basis.
- `kyc_profiles` — `unverified → pending → verified → rejected → expired`, with
  expiry enforced by `financial_eligibility`.

### 2.7 Providers, reconciliation, social payments
- `provider_accounts`, `provider_events` — webhook events deduplicated by
  `(provider_id, event_id)`, with `signature_valid`, `processed`, `payload`.
- `reconciliation_runs` — daily provider ↔ ledger reconciliation bookkeeping.
- `merchant_accounts`, `payment_requests`, `red_packets`, `red_packet_claims`,
  `refunds_disputes` — groundwork for the social/merchant stages.

---

## 3. Key functions

| Function | Caller | Purpose |
|----------|--------|---------|
| `financial_post_journal(...)` | `service_role` | The **only** balance-mutating primitive. Balanced, idempotent, append-only. |
| `financial_place_hold(...)` / `financial_release_hold(...)` | `service_role` | Reserve / release available funds. |
| `financial_transfer(...)` | `authenticated` | P2P transfer: eligibility → fee → hold → journal → settle, fully idempotent. |
| `financial_quote(...)` | `authenticated` | Precision-checked fee/rate quote. |
| `financial_create_payment_intent(...)` | `authenticated` | Creates an intent bound to an idempotency key + payload hash. |
| `financial_settle_payment_intent(...)` | `service_role` | Settles a deposit/withdrawal from a verified provider event. |
| `financial_refund(...)` | `service_role` | Posts compensating entries; full reversal for multi-entry journals. |
| `financial_ingest_provider_event(...)` | `service_role` | Verifies + dedupes webhooks; persists invalid ones for audit. |
| `financial_eligibility(...)` | internal | Country/asset/method + KYC gate. |
| `financial_check_integrity()` | `authenticated`, `service_role` | Journals balanced, cached balances match entries, holds within balance. |

### Read models
- `financial_account_summary` (`security_invoker` view) — per-account
  `balance`, `held`, `available`, asset metadata. This is the model the Android
  client should read (PR 06 groundwork).
- `financial_ledger_view` — human-readable journal/entry view.

---

## 4. Row Level Security

RLS is enabled on all 18 tables. Users can read only their own accounts,
entries, journals, holds, quotes, intents, KYC profile, merchant record, payment
requests, red packets and refunds. `financial_assets` and
`country_capabilities` are readable by any authenticated user (so the client can
render "not available in your country"); `fee_rules` only where `is_active`.
Writes are denied to clients entirely.

---

## 5. Test coverage

`supabase/tests/financial_ledger/` runs against a throwaway PostgreSQL database
and asserts **46 checks** across 23 groups:

| Group | Scenario |
|-------|----------|
| T01 | Deny by default: 4 assets disabled, 0 country rows |
| T02 | Transfer blocked while asset disabled |
| T03 | Deposit settles only through a verified provider event |
| T04 | Balanced 3-entry transfer journal with fee |
| T05 | Idempotent replay, no double debit |
| T06 | Same key + different payload rejected |
| T07 | Over-balance rejected, no journal |
| T08 | Sequential double-spend rejected |
| T09 | Unbalanced journal rejected |
| T10 | Cross-asset journal rejected |
| T11 | Precision guards (USD 2dp, USDT 6dp) |
| T12 | Journals/entries append-only |
| T13 | Full refund posts compensating entries |
| T14 | Partial refund of multi-entry journal rejected |
| T15 | Invalid webhook signature rejected **and persisted** |
| T16 | Duplicate webhook stored once |
| T17 | Provider amount mismatch blocks settlement |
| T18 | Unsupported country denied |
| T19 | Expired KYC blocked |
| T20 | Clients cannot insert/update accounts or call `post_journal` |
| T21 | Cross-user reads blocked by RLS |
| T22 | Integrity checks all pass |
| T23 | Fee revenue separately accounted and matches ledger |

Run locally:

```bash
sudo -u postgres bash supabase/tests/financial_ledger/run.sh
sudo -u postgres bash supabase/tests/wallet_ledger/run.sh   # legacy regression
```

Both suites must print only `PASS` lines.

---

## 6. What is intentionally **not** enabled

- No asset is enabled; no country capability exists; real-money P2P stays off.
- No provider adapter is wired to a live custody/banking/card/crypto provider.
- No private keys are stored anywhere in the app or database.
- Payouts remain pending until reconciliation (provider adapters land in later
  PRs).

Activating any of the above requires, per the roadmap: a signed provider
contract, a completed legal/regulatory review (including the Bangladesh
control), and an explicit operator change to `financial_assets.is_enabled` /
`country_capabilities.is_enabled`.

---

## 7. Next steps (roadmap)

1. **PR 04–05** — Provider adapter interface + sandbox adapters (custody,
   banking, cards, crypto), signature verification per provider.
2. **PR 06** — Android read models and repositories over
   `financial_account_summary`; wallet overview / assets / history screens.
3. **PR 07–09** — Deposit, withdrawal, transfer, exchange flows with server-side
   quotes and eligibility.
4. **PR 10–12** — Merchant checkout, payment requests, red packets, refunds and
   daily reconciliation jobs.
