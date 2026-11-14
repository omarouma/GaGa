#!/usr/bin/env bash
# Reproducible verification harness for the GaGa financial ledger.
#
# Creates a throwaway database that mirrors the Supabase primitives the
# migration depends on (roles, auth.uid(), public.users, blocked_users,
# permissive default grants), applies the financial-foundation migration, then
# runs the adversarial test suite. Nothing here touches production.
#
# Requirements: local PostgreSQL 15+ where you can create databases.
# Usage: ./run.sh            (PGPORT=5433 ./run.sh to pick a port)
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../../.." && pwd)"
MIG="$ROOT/supabase/migrations/20261115090000_financial_ledger_foundation.sql"

PORT="${PGPORT:-5432}"
DB="${PGDATABASE:-gaga_financial_test}"
PSQL=(psql -p "$PORT" -v ON_ERROR_STOP=1 -q)

echo "### rebuilding '$DB' on port $PORT"
dropdb -p "$PORT" --if-exists "$DB"
createdb -p "$PORT" "$DB"

echo "### harness (Supabase primitives)"
"${PSQL[@]}" -d "$DB" -f "$HERE/harness.sql"

echo "### migration"
"${PSQL[@]}" -d "$DB" -f "$MIG"

echo "### tests"
"${PSQL[@]}" -d "$DB" -f "$HERE/test.sql"

echo
echo "### done — every line above should read PASS."
