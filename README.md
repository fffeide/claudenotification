<p align="center"><img src="tv-app/art/icon.png" width="112" alt=""></p>

<h1 align="center">Timbre</h1>

<p align="center">Avisos con sonido en tu Android TV / Google TV, <b>encima de lo que estés mirando</b>.<br>
Gratis, sin cuentas, sin publicidad y sin juntar datos. Licencia MIT.</p>

<p align="center"><i>Notifications on top of anything you're watching on Android TV. Free, no accounts, no tracking.</i></p>

---

Mandás un aviso desde cualquier lado (un script, tu app, Claude Code, el celu) y
en la tele aparece un cartel en una esquina, con una campanita, aunque estés en
YouTube, Netflix o mirando un partido.

```bash
curl -d "La pizza está lista 🍕" ntfy.sh/tu-tema
```

## Cómo funciona

```
tu script / app / Claude Code ──▶ ntfy (servidor de avisos) ──▶ Timbre en la tele
```

Timbre usa [ntfy](https://ntfy.sh), un servicio libre de avisos. Cada tele tiene
un **tema**: un nombre al azar que funciona como contraseña. Lo que se mande a
ese tema aparece en esa tele. No hay cuentas ni registro.

## 1. Instalar Timbre en la tele

1. En la tele, desde Google Play, instalá **Downloader** (gratis).
2. Ajustes → Apps → Seguridad y restricciones (o "Acceso especial de apps") →
   **Fuentes desconocidas** → activá **Downloader**.
   *En Google TV, si no aparece: Ajustes → Sistema → Acerca de → apretá 7 veces
   "Compilación del SO" para activar las opciones de desarrollador.*
3. En Downloader escribí esta dirección → **Instalar**:
   ```
   https://github.com/fffeide/claudenotification/raw/HEAD/timbre.apk
   ```
   *Truco: con la app **Google TV** del celu, tocá el ícono de teclado y pegá el link.*
4. Abrí **Timbre** y seguí los 3 pasos:
   1. **Tu timbre**: la tele crea un tema privado y te muestra un **código QR**.
      Escanealo con el celu para copiar el tema o mandar una prueba.
      (Si ya tenés un tema, elegí "Ya tengo un tema".)
   2. **Permiso**: activá "mostrar sobre otras apps" para que el cartel aparezca
      encima de todo. La app detecta sola cuando lo activaste.
   3. **Probalo**: mandá un aviso y la app te muestra "¡Llegó!".

Timbre arranca sola cuando prendés la tele.

## 2. Mandar avisos

Con tu tema (el que muestra la app en **Tu tema**):

**Desde la terminal**
```bash
curl -H "Title: Backup terminado" -d "Se copiaron 3.200 fotos" ntfy.sh/TU-TEMA
```

**Desde el celu**: escaneá el QR de la tele; se abre la página de tu tema en
ntfy y ahí podés escribir y mandar.

**Desde tu código** (cualquier lenguaje que haga un POST):
```js
await fetch("https://ntfy.sh", {
  method: "POST",
  body: JSON.stringify({ topic: TEMA, title: "Pedido nuevo", message: "Mesa 4" }),
});
```

**Con el script incluido** (`bin/notify-tv`, necesita `curl` y `jq`):
```bash
NTFY_TOPIC=TU-TEMA bin/notify-tv "Título" "Mensaje"
```

### Con Claude Code

Dos avisos automáticos, en todos tus proyectos, sin tocar los repos:

- **✅ Claude terminó · proyecto**: cada vez que Claude termina de responder.
- **✋ Claude te necesita · proyecto**: cuando pide permiso o espera tu respuesta.

En tu compu, una sola vez:
```bash
git clone https://github.com/fffeide/claudenotification
cd claudenotification && NTFY_TOPIC=TU-TEMA ./install.sh
```
Se guarda en `~/.claude/settings.json` (tu configuración, no la del proyecto).
Reiniciá Claude Code y listo.

En **Claude Code en la nube** (claude.ai/code), en la configuración del entorno:
red → permitir `ntfy.sh`; variable `NTFY_TOPIC`; y como script de configuración:
```bash
command -v jq >/dev/null || apt-get install -y jq
rm -rf /tmp/claudenotification
git clone -q --depth 1 https://github.com/fffeide/claudenotification /tmp/claudenotification
bash /tmp/claudenotification/install.sh
```

## Privacidad

- **Timbre no junta datos**: no hay cuentas, analíticas ni publicidad. Lo único
  que guarda la tele es tu configuración y los últimos 20 avisos.
- **Tu tema es tu llave.** Quien lo sepa puede leer y mandar avisos a tu tele.
  La app lo genera al azar (16 caracteres); no lo publiques ni lo subas a un repo.
  Si se filtra, en **Tu tema → Crear un tema nuevo**.
- **ntfy.sh es un servidor público** (y guarda los avisos unas horas). Para que
  nada pase por terceros, podés usar tu propio servidor ntfy: en la tele,
  **Ajustes → Servidor** y, si pide usuario, **Token de acceso**. En los
  scripts: `NTFY_SERVER` y `NTFY_TOKEN`.
- No mandes datos sensibles (contraseñas, datos de clientes) en los avisos.

## Ajustes de la tele

Dónde aparece (arriba a la derecha, arriba a la izquierda, abajo a la derecha),
tamaño (chico, mediano, grande), cuánto dura, sonido, tema, servidor y token.
Si la tele tiene desactivadas las animaciones (accesibilidad), el cartel
aparece sin movimiento.

### Si no aparece el permiso "mostrar sobre otras apps"

Algunas teles esconden esa pantalla. Sin el permiso igual suena y muestra un
aviso corto. Para el cartel completo, dalo una vez por ADB:
```bash
adb connect IP_DE_LA_TELE
adb shell appops set app.timbre.tv SYSTEM_ALERT_WINDOW allow
```
(Activá antes "Depuración por red" en las opciones de desarrollador de la tele.
Desde un celu Android sirve la app gratuita "Remote ADB Shell".)

## Qué hay en el repo

| Ruta | Qué es |
|---|---|
| `timbre.apk` | La app lista para instalar. |
| `tv-app/` | Código de la app (Java, sin dependencias salvo el generador de QR). |
| `tv-app/art/make_art.py` | Genera el ícono y el banner. |
| `bin/notify-tv` | Script para mandar avisos. |
| `hooks/` | Hooks de Claude Code (`Stop` y `Notification`). |
| `install.sh` | Instala los hooks en `~/.claude` (o `--project DIR`). |

## Compilar

Android SDK 34, Java 17 y Gradle:
```bash
cd tv-app && gradle assembleRelease
```
Sin configurar nada se firma con tu clave de depuración. Para una versión
oficial, la clave de firma **no está en el repo**: definí `TIMBRE_KEYSTORE`,
`TIMBRE_STORE_PASSWORD` (y si hace falta `TIMBRE_KEY_ALIAS`,
`TIMBRE_KEY_PASSWORD`).

## Desinstalar los hooks

Sacá de `~/.claude/settings.json` los bloques que apuntan a
`claudenotification/hooks/` (en `Stop` y `Notification`) y `NTFY_TOPIC` de `env`;
borrá `~/.claude/claudenotification`.

## Licencia

[MIT](LICENSE).
