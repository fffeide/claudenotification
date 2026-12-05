#!/usr/bin/env bash
# Timbre: instala los avisos a la tele como hooks de Claude Code:
#   Stop         → cuando Claude termina de responder
#   Notification → cuando Claude te necesita (permiso o respuesta)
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
cp "$src/hooks/claude-stop.sh" "$src/hooks/claude-notification.sh" "$dest/hooks/"
chmod +x "$dest/bin/notify-tv" "$dest/hooks/"*.sh

settings="$target/settings.json"
[ -f "$settings" ] || echo '{}' > "$settings"

# Agrega (o reemplaza) nuestro hook en un evento, sin tocar los demás hooks.
add_hook() {
  local event="$1" script="$2" tmp
  tmp="$(mktemp)"
  jq --arg ev "$event" --arg cmd "\"$dest/hooks/$script\"" --arg mark "claudenotification/hooks/$script" '
    .hooks[$ev] = (
      [ (.hooks[$ev] // [])[]
        | .hooks = [ (.hooks // [])[] | select((.command // "") | contains($mark) | not) ]
        | select((.hooks | length) > 0) ]
      + [ { hooks: [ { type: "command", command: $cmd, timeout: 15 } ] } ]
    )' "$settings" > "$tmp" && mv "$tmp" "$settings"
}
add_hook Stop claude-stop.sh
add_hook Notification claude-notification.sh

# Si pasaste NTFY_TOPIC, queda guardado en la config de Claude Code ("env"),
# así funciona en todos los proyectos sin tocar .bashrc ni los repos.
if [ -n "${NTFY_TOPIC:-}" ]; then
  tmp="$(mktemp)"
  jq --arg t "$NTFY_TOPIC" '.env.NTFY_TOPIC = $t' "$settings" > "$tmp" && mv "$tmp" "$settings"
  echo "Tema guardado en $settings"
fi

echo "Listo: avisos instalados en $settings"
echo "Herramienta para tus apps: $dest/bin/notify-tv \"Título\" \"Mensaje\""
[ -z "${NTFY_TOPIC:-}" ] && echo "Falta el tema: corré de nuevo con  NTFY_TOPIC=tu-tema ./install.sh"
exit 0
