#!/bin/bash
# Backs up the MiPisto database to ~/.myxpends/backups (readable only by you; the newest 30 are kept).
#   scripts/backup.sh
# If the daily run fails, a window says so and stays up to 12 hours; in a terminal, the error is enough.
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
reason="See ~/.myxpends/backup.log."

finish() {
  status=$?
  rm -f "$file.part"
  if [ "$status" -ne 0 ] && [ ! -t 2 ]; then
    last="$(ls -1t "$dir"/mipisto-*.dump 2>/dev/null | head -n 1 || true)"
    # It must close by itself: launchd does not start the next backup while this one is still running.
    osascript - "$reason Last good backup: $([ -n "$last" ] && date -r "$last" '+%d/%m/%Y %H:%M' || echo none)." <<'APPLESCRIPT' > /dev/null || true
on run argv
  display alert "MiPisto was not backed up" message (item 1 of argv) as critical giving up after 43200
end run
APPLESCRIPT
  fi
  exit "$status"
}
trap finish EXIT

if ! docker info > /dev/null 2>&1; then
  reason="Docker is not running. Open it, then run scripts/backup.sh."
  echo "$(date '+%Y-%m-%d %H:%M') Backup failed: Docker is not running" >&2
  exit 1
fi

db pg_dump -U myxpends -d myxpends --format=custom > "$file.part"
# A dump that cannot be listed, or has no transactions table, must never count as a backup.
contents="$(db pg_restore --list < "$file.part")"
grep -q 'TABLE DATA public transactions ' <<< "$contents" || { echo "Backup failed: the dump is incomplete" >&2; exit 1; }
mv "$file.part" "$file"

# Only after a good new backup are the oldest ones removed.
ls -1t "$dir"/mipisto-*.dump | tail -n +$((keep + 1)) | while IFS= read -r old; do rm -f "$old"; done
echo "Backup saved: $file ($(du -h "$file" | cut -f1 | tr -d ' '))"
