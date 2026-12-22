#!/bin/bash
# Backs up the MiPisto database to ~/.myxpends/backups (readable only by you; the newest 30 are kept).
#   scripts/backup.sh
# MIPISTO_BACKUP_DIR changes the folder, MIPISTO_COMPOSE_FILE the database (used to test restores).
set -euo pipefail
umask 077
export PATH="$PATH:$HOME/.docker/bin:/usr/local/bin:/opt/homebrew/bin"   # launchd starts with a minimal PATH

root="$(cd "$(dirname "$0")/.." && pwd)"
compose="${MIPISTO_COMPOSE_FILE:-$root/compose.yaml}"
dir="${MIPISTO_BACKUP_DIR:-$HOME/.myxpends/backups}"
keep=30

db() { docker compose -f "$compose" exec -T postgres "$@"; }

mkdir -p "$dir"
file="$dir/mipisto-$(date +%Y%m%d-%H%M%S).dump"
trap 'rm -f "$file.part"' EXIT

db pg_dump -U myxpends -d myxpends --format=custom > "$file.part"
# A dump that cannot be listed, or has no transactions table, must never count as a backup.
contents="$(db pg_restore --list < "$file.part")"
grep -q 'TABLE DATA public transactions ' <<< "$contents" || { echo "Backup failed: the dump is incomplete" >&2; exit 1; }
mv "$file.part" "$file"

# Only after a good new backup are the oldest ones removed.
ls -1t "$dir"/mipisto-*.dump | tail -n +$((keep + 1)) | while IFS= read -r old; do rm -f "$old"; done
echo "Backup saved: $file ($(du -h "$file" | cut -f1 | tr -d ' '))"
