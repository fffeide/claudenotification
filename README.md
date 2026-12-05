# claudenotification

Avisos con sonido en la **Android / Google TV** para:

- cada vez que **Claude Code termina de responder** o **te necesita** (pide permiso o espera tu respuesta), en cualquier proyecto;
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
| `hooks/claude-stop.sh` | Hook `Stop`: "✅ Claude terminó · proyecto" con el último renglón de la respuesta. |
| `hooks/claude-notification.sh` | Hook `Notification`: "✋ Claude te necesita · proyecto" cuando pide permiso o espera tu respuesta. |
| `tv-app/` | App para Android/Google TV que muestra el cartel encima de cualquier cosa. |
| `claude-tv.apk` | La app ya compilada, lista para instalar en la tele. |
| `install.sh` | Instala los dos hooks. Sin argumentos: para todos los proyectos (`~/.claude`). Con `--project DIR`: solo ese. Con `NTFY_TOPIC=…` delante, guarda también el tema. |

Necesita `bash`, `curl` y `jq`.

## Variables

| Variable | Para qué |
|---|---|
| `NTFY_TOPIC` | Tema de ntfy al que está suscripta la tele. Largo y difícil de adivinar: quien lo sepa puede leer y mandar avisos. |
| `NTFY_SERVER` | Opcional, servidor ntfy propio (por defecto `https://ntfy.sh`). |
| `NTFY_PRIORITY` | Opcional, 1–5 (por defecto 5, suena fuerte). |
| `TV_WEBHOOK_URL` | Opcional, recibe `POST {"title","message"}`. |

Sin `NTFY_TOPIC` ni `TV_WEBHOOK_URL` no hace nada (no rompe nada).

## Conectar tus proyectos de Claude Code

Nada de esto se guarda adentro de tus proyectos: va en la configuración de
Claude Code de tu usuario (`~/.claude`) o en el entorno de la nube. Los repos
que entregás a clientes quedan limpios.

### Claude Code en tu compu (terminal, app de escritorio o editor)

Una sola vez, y sirve para **todos** los proyectos:

```bash
git clone https://github.com/fffeide/claudenotification
cd claudenotification
NTFY_TOPIC=tu-tema ./install.sh
```

Reiniciá Claude Code. Desde ahí, cada respuesta terminada y cada pedido de
permiso aparecen en la tele.

### Claude Code en la nube (claude.ai/code)

Cada sesión corre en un *entorno*. En la configuración del entorno que uses:

1. Red → hosts permitidos: agregá `ntfy.sh`.
2. Variables: `NTFY_TOPIC=tu-tema`.
3. Script de configuración:

```bash
command -v jq >/dev/null || apt-get install -y jq
rm -rf /tmp/claudenotification
git clone -q --depth 1 https://github.com/fffeide/claudenotification /tmp/claudenotification
bash /tmp/claudenotification/install.sh
```

El entorno `claudenotification` ya tiene todo esto. Para que te avise mientras
trabajás en otro proyecto, sumá esos tres puntos al entorno de ese proyecto (o
al entorno *Default*, que usan todos). Es configuración de tu cuenta, no del repo.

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

## Configurar la tele: app Claude TV (gratis)

`tv-app/` es una app propia para Android / Google TV. Queda escuchando tu tema
de ntfy y, cuando llega un aviso, muestra un **cartel arriba a la derecha,
encima de lo que estés mirando** (Netflix, YouTube, la tele, lo que sea), con
una campanita. Arranca sola al prender la tele. No necesita cuenta ni nada pago.

### Instalarla (una sola vez)

1. En la tele, desde Google Play, instalá **Downloader** (de AFTVnews, gratis).
2. Ajustes de la tele → Apps → Seguridad y restricciones (o "Acceso especial
   de apps") → **Fuentes desconocidas** → activá **Downloader**.
   En Google TV, si no aparece: Ajustes → Sistema → Acerca de → apretá
   7 veces "Compilación del SO Android TV" para activar las opciones de
   desarrollador, y volvé a buscarlo.
3. Abrí Downloader y escribí esta dirección:
   `https://github.com/fffeide/claudenotification/raw/HEAD/claude-tv.apk`
   → Ir → **Instalar**.
4. Abrí **Claude TV** (aparece en tus apps) y seguí los 3 pasos:
   1. **Conectá tu tema** (el mismo que `NTFY_TOPIC`). Truco: pegalo desde la
      app Google TV del celu (ícono de teclado). La app prueba la conexión.
   2. **Permiso para aparecer sobre otras apps**: se abre la pantalla, activás
      Claude TV, volvés, y la app lo detecta sola.
   3. **Probalo**: botón de prueba, o mandá un aviso real y la app te muestra
      "¡Llegó!".

Después queda la pantalla principal con el estado ("Escuchando"), los últimos
avisos y **Ajustes**: dónde aparece (arriba a la derecha, arriba a la
izquierda, abajo a la derecha), tamaño (chico, mediano, grande; viene en
chico), cuánto dura y si suena.

### El cartel

- Entra deslizándose desde el borde en 420 ms con una curva que arranca rápido
  y frena suave; sale por el mismo lado y más rápido (220 ms).
- Hasta 3 avisos apilados: los anteriores se corren con animación.
- Una barra fina abajo muestra cuánto tiempo le queda.
- Si en la tele están desactivadas las animaciones (accesibilidad), aparece y
  desaparece sin movimiento.
### Si no aparece el permiso "mostrar sobre otras apps"

Algunas teles esconden esa pantalla. Sin el permiso igual suena y muestra un
aviso corto abajo. Para el cartel completo, dalo una vez por ADB (gratis):

1. En la tele activá las opciones de desarrollador (paso 2 de arriba) y
   adentro **Depuración USB / por red**. Anotá la IP de la tele
   (Ajustes → Red).
2. Desde una compu con las *platform-tools* de Android:
   ```bash
   adb connect IP_DE_LA_TELE
   adb shell appops set ar.claude.tv SYSTEM_ALERT_WINDOW allow
   ```
   (Desde un celular Android sirve la app gratuita "Remote ADB Shell".)

### Actualizarla o compilarla

El APK compilado está en la raíz del repo (`claude-tv.apk`). Para compilar: Android SDK 34 y
`cd tv-app && gradle assembleRelease`. La clave de firma
(`tv-app/app/claude-tv.keystore`) está en el repo a propósito, para que cada
versión nueva se instale encima de la anterior; es una app personal.

### Alternativa: app ntfy

La app **ntfy** de Google Play también recibe los avisos, pero en la mayoría
de las Google TV no muestra ventana sobre lo que estás viendo: solo suena y
queda en el panel de notificaciones.

## Desinstalar

Sacá los bloques que apuntan a `claudenotification/hooks/` (en `Stop` y `Notification`) y la línea `NTFY_TOPIC` de `env` en
`~/.claude/settings.json` (o el del proyecto) y borrá `~/.claude/claudenotification`.
