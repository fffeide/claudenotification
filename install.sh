#!/usr/bin/env bash
# Instala el aviso a la tele como hook "Stop" de Claude Code.
#   ./install.sh               → para todos los proyectos (~/.claude/settings.json)
#   ./install.sh --project DIR → solo para ese proyecto (DIR/.claude/settings.json)
# Se puede correr varias veces: no duplica el hook.
set -euo pipefail

command -v jq >/dev/null 2>&1 || { echo "Falta jq (apt-get install -y jq / brew install jq)"; exit 1; }
src="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [ "${1:-}" = "--project" ]; then
  target="$(cd "${2:?Falta el directorio del proyecto}" && pwd)/.claude"
else
  target="$HOME/.claude"
fi

dest="$target/claudenotification"
mkdir -p "$dest/bin" "$dest/hooks"
cp "$src/bin/notify-tv" "$dest/bin/"
cp "$src/hooks/claude-stop.sh" "$dest/hooks/"
chmod +x "$dest/bin/notify-tv" "$dest/hooks/claude-stop.sh"

settings="$target/settings.json"
[ -f "$settings" ] || echo '{}' > "$settings"
cmd="\"$dest/hooks/claude-stop.sh\""

tmp="$(mktemp)"
jq --arg cmd "$cmd" '
  .hooks.Stop = (
    [ (.hooks.Stop // [])[]
      | .hooks = [ (.hooks // [])[] | select((.command // "") | contains("claudenotification/hooks/claude-stop.sh") | not) ]
      | select((.hooks | length) > 0) ]
    + [ { hooks: [ { type: "command", command: $cmd, timeout: 15 } ] } ]
  )' "$settings" > "$tmp" && mv "$tmp" "$settings"

echo "Listo: hook instalado en $settings"
echo "Herramienta para tus apps: $dest/bin/notify-tv \"Título\" \"Mensaje\""
[ -z "${NTFY_TOPIC:-}" ] && echo "Acordate de definir NTFY_TOPIC (y permitir ntfy.sh si corrés en la nube)."
exit 0
