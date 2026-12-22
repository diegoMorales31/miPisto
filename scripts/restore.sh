#!/bin/bash
# Replaces the MiPisto database with a backup. Stop the app first.
#   scripts/restore.sh ~/.myxpends/backups/mipisto-YYYYMMDD-HHMMSS.dump
# The current data is backed up first, and the restore is all or nothing.
set -euo pipefail
umask 077
export PATH="$PATH:$HOME/.docker/bin:/usr/local/bin:/opt/homebrew/bin"

root="$(cd "$(dirname "$0")/.." && pwd)"
compose="${MIPISTO_COMPOSE_FILE:-$root/compose.yaml}"
file="${1:-}"
[ -f "$file" ] || { echo "Usage: scripts/restore.sh <backup file>" >&2; exit 1; }

db() { docker compose -f "$compose" exec -T postgres "$@"; }
sql() { db psql -U myxpends -d myxpends -v ON_ERROR_STOP=1 -qAt "$@"; }

script="$(mktemp)"
trap 'rm -f "$script"' EXIT
# Written out in full first, so a damaged backup is found before anything is replaced.
{
  echo 'DROP SCHEMA public CASCADE; CREATE SCHEMA public;'
  db pg_restore --no-owner --file=- < "$file"
} > "$script"
grep -q '^COPY public.transactions ' "$script" || { echo "Not a MiPisto backup: $file" >&2; exit 1; }

others="$(sql -c "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND pid <> pg_backend_pid()" < /dev/null)"
[ "$others" = 0 ] || { echo "The database is in use ($others connections). Stop MiPisto first." >&2; exit 1; }

read -r -p "Replace ALL current MiPisto data with $(basename "$file")? Type yes: " answer
[ "$answer" = yes ] || { echo "Nothing changed."; exit 1; }

if [ -n "$(sql -c "SELECT to_regclass('public.transactions')" < /dev/null)" ]; then
  # Pruning may remove the file being restored; its contents are already in $script.
  "$root/scripts/backup.sh"
fi
sql --single-transaction < "$script" > /dev/null
echo "Restored. Transactions: $(sql -c 'SELECT count(*) FROM transactions' < /dev/null)"
