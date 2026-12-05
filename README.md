# claudenotification

Avisos con sonido en la **Android / Google TV** para:

- cada vez que **Claude Code termina una tarea**, en cualquier proyecto;
- cualquier evento de **las apps que estés armando** (`notify-tv "Título" "Mensaje"`).

## Cómo viaja el aviso

```
Claude Code / tu app ──POST──▶ ntfy.sh/<tema> ──▶ app ntfy en la tele (sonido + aviso)
                           └─▶ TV_WEBHOOK_URL (opcional, p. ej. Home Assistant)
```

Las sesiones de Claude en la nube no ven la red de tu casa, por eso el aviso
pasa por [ntfy.sh](https://ntfy.sh) (gratis, sin cuenta).

## Qué hay

| Ruta | Qué es |
|---|---|
| `bin/notify-tv` | Manda un aviso. `notify-tv "Título" "Mensaje"` o el mensaje por stdin. |
| `hooks/claude-stop.sh` | Hook `Stop` de Claude Code: avisa con el nombre del proyecto y el último renglón de la respuesta. |
| `install.sh` | Instala el hook. Sin argumentos: para todos los proyectos (`~/.claude`). Con `--project DIR`: solo ese. |

Necesita `bash`, `curl` y `jq`.

## Variables

| Variable | Para qué |
|---|---|
| `NTFY_TOPIC` | Tema de ntfy al que está suscripta la tele. Largo y difícil de adivinar: quien lo sepa puede leer y mandar avisos. |
| `NTFY_SERVER` | Opcional, servidor ntfy propio (por defecto `https://ntfy.sh`). |
| `NTFY_PRIORITY` | Opcional, 1–5 (por defecto 5, suena fuerte). |
| `TV_WEBHOOK_URL` | Opcional, recibe `POST {"title","message"}`. |

Sin `NTFY_TOPIC` ni `TV_WEBHOOK_URL` no hace nada (no rompe nada).

## Instalar

En tu compu:

```bash
git clone https://github.com/fffeide/claudenotification
cd claudenotification && ./install.sh
export NTFY_TOPIC=tu-tema-secreto   # ponelo en ~/.bashrc o ~/.zshrc
```

En las sesiones de Claude en la nube (claude.ai/code), en la configuración
del entorno:

1. Red: agregá el host `ntfy.sh`.
2. Variables: `NTFY_TOPIC=tu-tema-secreto`.
3. Script de configuración:

```bash
command -v jq >/dev/null || apt-get install -y jq
rm -rf /tmp/claudenotification
git clone -q --depth 1 https://github.com/fffeide/claudenotification /tmp/claudenotification
bash /tmp/claudenotification/install.sh
```

## Usarlo desde tus apps

```bash
notify-tv "Aquiles" "Entró un pedido nuevo"
```

O directo por HTTP, desde cualquier lenguaje:

```bash
curl -H "Title: Aquiles" -H "Priority: 5" -d "Entró un pedido nuevo" https://ntfy.sh/$NTFY_TOPIC
```

```js
await fetch("https://ntfy.sh", {
  method: "POST",
  body: JSON.stringify({ topic: TOPIC, title: "Aquiles", message: "Pedido nuevo", priority: 5 }),
});
```

## Configurar la tele

### Opción A: app ntfy (la más simple)

1. En la Android/Google TV instalá **ntfy** desde Google Play
   (si no aparece, el APK de F-Droid con la app "Downloader").
2. Abrí ntfy → **+** → escribí el mismo tema que `NTFY_TOPIC` → Suscribirse.
3. En el tema: Configuración → Notificaciones → prioridad alta/urgente con sonido.
   En los Ajustes de la tele, permitile a ntfy mostrar notificaciones.
4. Probá: `curl -d "Prueba" ntfy.sh/<tu-tema>`

Algunas Google TV no muestran ventanitas de apps de terceros (suena y queda en
el panel de notificaciones). Si querés un cartel sobre la imagen, usá la B.

### Opción B: cartel sobre la imagen con Home Assistant

1. En la tele instalá **Notifications for Android TV / Fire TV** (o **PiPup**).
2. En Home Assistant agregá la integración *Notifications for Android TV* con la IP de la tele.
3. Creá una automatización con disparador **webhook** (expuesto con Nabu Casa) y
   poné esa URL en `TV_WEBHOOK_URL`. Acción:

```yaml
action: notify.android_tv_living   # el nombre de tu tele
data:
  title: "{{ trigger.json.title }}"
  message: "{{ trigger.json.message }}"
  data:
    duration: 8
    position: top-right
```

## Desinstalar

Sacá el bloque que apunta a `claudenotification/hooks/claude-stop.sh` en
`~/.claude/settings.json` (o el del proyecto) y borrá `~/.claude/claudenotification`.
