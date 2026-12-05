#!/usr/bin/env bash
# Timbre · hook "Notification" de Claude Code: avisa cuando Claude te necesita
# (pide permiso para algo o está esperando tu respuesta).
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
input="$(cat)"

[ -z "${NTFY_TOPIC:-}" ] && [ -z "${TV_WEBHOOK_URL:-}" ] && exit 0
command -v jq >/dev/null 2>&1 || exit 0

cwd="$(printf '%s' "$input" | jq -r '.cwd // empty')"
project="$(basename "${CLAUDE_PROJECT_DIR:-${cwd:-$PWD}}")"
message="$(printf '%s' "$input" | jq -r '.message // "Claude está esperando tu respuesta."' | cut -c1-180)"

( "$here/../bin/notify-tv" "✋ Claude te necesita · ${project}" "$message" ) >/dev/null 2>&1 &
exit 0
