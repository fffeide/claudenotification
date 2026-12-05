#!/usr/bin/env bash
# Timbre · hook "Stop" de Claude Code: avisa a la tele cada vez que Claude termina de responder.
# Título: el proyecto. Mensaje: el último renglón de la respuesta de Claude.
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
input="$(cat)"

[ -z "${NTFY_TOPIC:-}" ] && [ -z "${TV_WEBHOOK_URL:-}" ] && exit 0
command -v jq >/dev/null 2>&1 || exit 0

# Si otro hook Stop hizo seguir a Claude, no avisar dos veces.
[ "$(printf '%s' "$input" | jq -r '.stop_hook_active // false')" = "true" ] && exit 0

cwd="$(printf '%s' "$input" | jq -r '.cwd // empty')"
project="$(basename "${CLAUDE_PROJECT_DIR:-${cwd:-$PWD}}")"
message="Tarea lista."

transcript="$(printf '%s' "$input" | jq -r '.transcript_path // empty')"
if [ -n "$transcript" ] && [ -f "$transcript" ]; then
  last="$(tail -n 200 "$transcript" \
    | jq -r 'select(.type=="assistant") | .message.content[]? | select(.type=="text") | .text' 2>/dev/null \
    | grep -v '^[[:space:]]*$' | tail -n 1 | sed 's/[*`#>]//g; s/^[[:space:]-]*//' | cut -c1-180)"
  [ -n "$last" ] && message="$last"
fi

# En segundo plano, para no demorar a Claude.
( "$here/../bin/notify-tv" "✅ Claude terminó · ${project}" "$message" ) >/dev/null 2>&1 &
exit 0
