package app.timbre.tv;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import io.nayuki.qrcodegen.QrCode;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Onboarding en 3 pasos, inicio y ajustes de Timbre. Todo pensado para el control remoto. */
public class MainActivity extends Activity {
    private enum Screen { WELCOME, TOPIC, CUSTOM_TOPIC, PERMISSION, TEST, HOME, SETTINGS, SERVER, TOKEN }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout holder;
    private View currentView;
    private Screen screen;
    private boolean topicFromHome;

    // Vistas que se actualizan solas.
    private TextView statusText;
    private View statusDot;
    private TextView permissionState;
    private Runnable afterPermission;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            updateStatus();
            if (screen == Screen.PERMISSION && afterPermission != null && Overlay.canDraw(MainActivity.this)) {
                Runnable r = afterPermission; afterPermission = null; r.run();
            }
            ui.postDelayed(this, 1000);
        }
    };

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        holder = new FrameLayout(this);
        holder.setBackgroundColor(Ui.BG);
        setContentView(holder);
        if (Prefs.onboarded(this)) ListenerService.start(this);
        go(Prefs.onboarded(this) ? Screen.HOME : Screen.WELCOME, true);
    }

    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onDestroy() { ListenerService.onMessage = null; super.onDestroy(); }

    @Override
    public void onBackPressed() {
        switch (screen) {
            case TOPIC: go(topicFromHome ? Screen.HOME : Screen.WELCOME, false); break;
            case CUSTOM_TOPIC: go(Screen.TOPIC, false); break;
            case PERMISSION: go(Screen.TOPIC, false); break;
            case TEST: go(Screen.PERMISSION, false); break;
            case SETTINGS: go(Screen.HOME, false); break;
            case SERVER: case TOKEN: go(Screen.SETTINGS, false); break;
            default: super.onBackPressed();
        }
    }

    // ================= Navegación =================

    private void go(Screen s, boolean forward) {
        screen = s;
        ListenerService.onMessage = null;
        statusText = null; statusDot = null; permissionState = null; afterPermission = null;
        View next;
        switch (s) {
            case WELCOME: next = welcome(); break;
            case TOPIC: next = topic(); break;
            case CUSTOM_TOPIC: next = customTopic(); break;
            case PERMISSION: next = permission(); break;
            case TEST: next = test(); break;
            case SETTINGS: next = settings(); break;
            case SERVER: next = serverScreen(); break;
            case TOKEN: next = tokenScreen(); break;
            default: next = home();
        }
        swap(next, forward);
    }

    /** Transición: la pantalla vieja se va rápido; la nueva entra escalonada. */
    private void swap(View next, boolean forward) {
        final View old = currentView;
        currentView = next;
        noClip(next);
        holder.addView(next, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        float shift = dp(24) * (forward ? 1 : -1);
        if (old != null) {
            if (Ui.motionEnabled()) {
                old.animate().alpha(0f).translationX(-shift).setDuration(160)
                        .setInterpolator(Ui.EASE_OUT).withEndAction(() -> holder.removeView(old)).start();
            } else {
                holder.removeView(old);
            }
        }
        List<View> items = new ArrayList<>();
        collect(next, items);
        long base = old == null ? 0 : 90;
        for (int i = 0; i < items.size(); i++) Ui.fadeIn(items.get(i), base + i * 50L);
        ui.post(() -> {
            View f = next.findViewWithTag("focus");
            if (f != null) f.requestFocus();
        });
    }

    /** Que nada se corte: el foco agranda los botones y la sombra sobresale. */
    private static void noClip(View v) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (!(g instanceof ScrollView)) g.setClipChildren(false);
            g.setClipToPadding(false);
            for (int i = 0; i < g.getChildCount(); i++) noClip(g.getChildAt(i));
        }
    }

    private void collect(View v, List<View> out) {
        if ("s".equals(v.getTag(R.id.stagger))) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private <T extends View> T s(T v) { v.setTag(R.id.stagger, "s"); return v; }

    // ================= Piezas =================

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** Fondo con un brillo cálido arriba a la izquierda. */
    private void glow(View v) {
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{Color.argb(46, 255, 181, 71), Color.argb(0, 255, 181, 71)});
        g.setGradientRadius(dp(620));
        g.setGradientCenter(0.12f, 0.05f);
        v.setBackground(g);
    }

    /** Pantalla de onboarding: texto a la izquierda, visual a la derecha, margen seguro de tele. */
    private View split(View left, View right) {
        LinearLayout r = row();
        r.setPadding(dp(80), dp(48), dp(80), dp(48));
        glow(r);
        r.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));
        if (right != null) {
            FrameLayout box = new FrameLayout(this);
            box.addView(right, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            r.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        return r;
    }

    private View steps(int n) {
        LinearLayout r = row();
        TextView label = Ui.text(this, "PASO " + n + " DE 3", 13, Ui.MUTED, true);
        label.setLetterSpacing(0.14f);
        r.addView(label);
        for (int i = 1; i <= 3; i++) {
            View d = new View(this);
            d.setBackground(Ui.rounded(i <= n ? Ui.ACCENT : Ui.SURFACE_HI, dp(3)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(i == n ? 28 : 8), dp(6));
            lp.leftMargin = dp(i == 1 ? 16 : 6);
            r.addView(d, lp);
        }
        return s(r);
    }

    private TextView title(String t) {
        TextView v = Ui.text(this, t, 38, Ui.TEXT, true);
        v.setPadding(0, dp(18), 0, 0);
        v.setLineSpacing(0, 1.05f);
        return s(v);
    }

    private TextView body(CharSequence t) {
        TextView v = Ui.text(this, t, 18, Ui.MUTED, false);
        v.setPadding(0, dp(14), 0, 0);
        v.setMaxWidth(dp(520));
        return s(v);
    }

    /** Botón para control remoto: el foco se ve (escala + borde) y el OK da feedback. */
    private TextView button(String label, boolean primary, Runnable action) {
        TextView b = Ui.text(this, label, 17, primary ? Ui.ON_ACCENT : Ui.TEXT, true);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(26), dp(14), dp(26), dp(14));
        GradientDrawable normal = Ui.rounded(primary ? Ui.ACCENT : Ui.SURFACE_HI, dp(14));
        GradientDrawable focused = Ui.rounded(primary ? Ui.ACCENT : Color.rgb(58, 59, 68), dp(14));
        focused.setStroke(dp(3), Ui.TEXT);
        b.setBackground(normal);
        b.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? focused : normal);
            float sc = has ? 1.05f : 1f;
            if (Ui.motionEnabled()) {
                v.animate().scaleX(sc).scaleY(sc).setDuration(160).setInterpolator(Ui.EASE_OUT).start();
            } else { v.setScaleX(sc); v.setScaleY(sc); }
        });
        b.setOnClickListener(v -> {
            if (Ui.motionEnabled()) {
                float sc = v.isFocused() ? 1.05f : 1f;
                v.animate().scaleX(sc * 0.95f).scaleY(sc * 0.95f).setDuration(90).setInterpolator(Ui.EASE_OUT)
                        .withEndAction(() -> v.animate().scaleX(sc).scaleY(sc).setDuration(160).start()).start();
            }
            action.run();
        });
        return b;
    }

    /** Botones uno debajo del otro: nunca se cortan, y con el control se baja natural. */
    private LinearLayout buttons(TextView... bs) {
        LinearLayout c = column();
        c.setPadding(0, dp(30), 0, 0);
        for (int i = 0; i < bs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(12);
            c.addView(bs[i], lp);
        }
        if (bs.length > 0) bs[0].setTag("focus");
        return s(c);
    }

    private View preview(String title, String message) {
        Card c = new Card(this, title, message, "Timbre · ahora", 0.8f);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(24), dp(24), dp(24), dp(24));
        wrap.addView(c.root, new FrameLayout.LayoutParams(dp(320), ViewGroup.LayoutParams.WRAP_CONTENT));
        if (Ui.motionEnabled()) {
            c.root.setAlpha(0f);
            c.root.setTranslationX(dp(32));
            c.root.setScaleX(0.96f); c.root.setScaleY(0.96f);
            c.root.animate().alpha(1f).translationX(0).scaleX(1f).scaleY(1f)
                    .setStartDelay(420).setDuration(420).setInterpolator(Ui.EASE_OUT).start();
            c.progress.animate().scaleX(0.35f).setStartDelay(840).setDuration(6000)
                    .setInterpolator(new android.view.animation.LinearInterpolator()).start();
        }
        return wrap;
    }

    private View pulseDot(int color) {
        View d = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        d.setBackground(g);
        d.setLayoutParams(new LinearLayout.LayoutParams(dp(10), dp(10)));
        if (Ui.motionEnabled()) {
            ObjectAnimator a = ObjectAnimator.ofFloat(d, "alpha", 1f, 0.35f);
            a.setDuration(1100);
            a.setRepeatMode(ValueAnimator.REVERSE);
            a.setRepeatCount(ValueAnimator.INFINITE);
            a.setInterpolator(Ui.EASE_IN_OUT);
            a.start();
        }
        return d;
    }

    private TextView code(String t) {
        TextView v = Ui.text(this, t, 15, Ui.TEXT, false);
        v.setTypeface(Typeface.MONOSPACE);
        v.setBackground(Ui.rounded(Ui.SURFACE, dp(10)));
        v.setPadding(dp(16), dp(12), dp(16), dp(12));
        return v;
    }

    private String host() { return Prefs.server(this).replaceFirst("^https?://", ""); }

    /** Código QR con la dirección del tema: se escanea con el celu y abre ntfy en el navegador. */
    private View qr(String text) {
        QrCode q = QrCode.encodeText(text, QrCode.Ecc.MEDIUM);
        int scale = 8, n = q.size;
        Bitmap bmp = Bitmap.createBitmap(n * scale, n * scale, Bitmap.Config.RGB_565);
        bmp.eraseColor(Color.WHITE);
        int[] black = new int[scale * scale];
        java.util.Arrays.fill(black, Color.BLACK);
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
                if (q.getModule(x, y)) bmp.setPixels(black, 0, scale, x * scale, y * scale, scale, scale);
        BitmapDrawable d = new BitmapDrawable(getResources(), bmp);
        d.setFilterBitmap(false);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(d);
        iv.setBackground(Ui.rounded(Color.WHITE, dp(18)));
        iv.setPadding(dp(16), dp(16), dp(16), dp(16));
        iv.setContentDescription("Código QR de tu tema");
        LinearLayout col = column();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(iv, new LinearLayout.LayoutParams(dp(220), dp(220)));
        TextView cap = Ui.text(this, "Escaneá con el celu para mandar\nuna prueba o copiar el tema", 14, Ui.MUTED, false);
        cap.setGravity(Gravity.CENTER);
        cap.setPadding(0, dp(14), 0, 0);
        col.addView(cap);
        return col;
    }

    // ================= Onboarding =================

    private View welcome() {
        LinearLayout l = column();
        ImageView bell = Ui.badge(this, 88);
        l.addView(s(bell));
        ui.postDelayed(() -> Ui.ring(bell), 700);
        l.addView(title("Tu tele te avisa."));
        l.addView(body("Timbre muestra un aviso con sonido encima de lo que estés mirando: "
                + "cuando termina una tarea, cuando una app te necesita o cuando vos quieras."));
        TextView small = Ui.text(this, "Gratis · sin cuentas · sin publicidad", 15, Ui.ACCENT, true);
        small.setPadding(0, dp(16), 0, 0);
        l.addView(s(small));
        l.addView(buttons(button("Empezar", true, () -> { topicFromHome = false; go(Screen.TOPIC, true); })));
        return split(l, preview("✅ Tarea terminada", "El sitio nuevo ya está publicado."));
    }

    private View topic() {
        String t = Prefs.ensureTopic(this);
        LinearLayout l = column();
        if (!topicFromHome) l.addView(steps(1));
        l.addView(title(topicFromHome ? "Tu tema" : "Este es tu timbre"));
        l.addView(body("Todo lo que se mande a este tema aparece en esta tele. "
                + "Es privado: funciona como una contraseña, no lo publiques."));

        TextView big = Ui.text(this, t, 30, Ui.ACCENT, true);
        big.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        big.setPadding(0, dp(22), 0, 0);
        big.setTextIsSelectable(false);
        l.addView(s(big));

        TextView how = Ui.text(this, "Para mandar un aviso desde una compu:", 15, Ui.MUTED, false);
        how.setPadding(0, dp(18), 0, dp(8));
        l.addView(s(how));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l.addView(s(code("curl -d \"Hola\" " + host() + "/" + t)), cp);

        TextView state = Ui.text(this, "", 16, Ui.MUTED, true);
        state.setPadding(0, dp(14), 0, 0);
        l.addView(state);

        if (topicFromHome) {
            TextView[] regen = new TextView[1];
            regen[0] = button("Crear un tema nuevo", false, () -> {
                if (!"confirm".equals(regen[0].getTag(R.id.confirm))) {
                    regen[0].setTag(R.id.confirm, "confirm");
                    regen[0].setText("¿Seguro? Lo de antes deja de llegar");
                    return;
                }
                Prefs.setTopic(this, Prefs.newTopic());
                ListenerService.restart(this);
                go(Screen.TOPIC, true);
            });
            l.addView(buttons(
                    button("Listo", true, () -> go(Screen.HOME, false)),
                    button("Usar un tema que ya tengo", false, () -> go(Screen.CUSTOM_TOPIC, true)),
                    regen[0]));
        } else {
            l.addView(buttons(
                    button("Seguir", true, () -> go(Screen.PERMISSION, true)),
                    button("Ya tengo un tema", false, () -> go(Screen.CUSTOM_TOPIC, true))));
        }

        ListenerService.restart(this);
        state.setText("Probando la conexión…");
        checkTopic(t, ok -> {
            state.setTextColor(ok ? Ui.OK : Ui.WARN);
            state.setText(ok ? "✓ Conectado" : "Sin conexión. Revisá el wifi de la tele.");
        });
        return split(l, qr(Prefs.server(this) + "/" + t));
    }

    /** Pantalla de texto reutilizable (tema propio, servidor, token). */
    private interface Saver { boolean save(String value, TextView result); }

    private View inputScreen(String heading, String text, String initial, String hint, boolean secret,
                             String saveLabel, Saver saver) {
        LinearLayout l = column();
        l.addView(title(heading));
        l.addView(body(text));

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(initial);
        input.setHint(hint);
        input.setHintTextColor(Ui.MUTED);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setPadding(dp(20), dp(16), dp(20), dp(16));
        GradientDrawable in = Ui.rounded(Ui.SURFACE, dp(14));
        GradientDrawable inFocus = Ui.rounded(Ui.SURFACE_HI, dp(14));
        inFocus.setStroke(dp(3), Ui.ACCENT);
        input.setBackground(in);
        input.setOnFocusChangeListener((v, has) -> v.setBackground(has ? inFocus : in));
        input.setTag("focus");
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(560), ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.topMargin = dp(26);
        l.addView(s(input), ip);

        TextView tip = Ui.text(this, "Truco: con la app Google TV del celu podés pegar texto (ícono ⌨).", 15, Ui.MUTED, false);
        tip.setPadding(0, dp(12), 0, 0);
        l.addView(s(tip));

        TextView result = Ui.text(this, "", 16, Ui.MUTED, true);
        result.setPadding(0, dp(16), 0, 0);
        l.addView(result);

        TextView save = button(saveLabel, true, () -> {
            if (!saver.save(input.getText().toString().trim(), result)) shake(input);
        });
        input.setOnEditorActionListener((v, id, e) -> { save.performClick(); return true; });
        LinearLayout b = buttons(save);
        save.setTag(null);
        l.addView(b);
        return split(l, null);
    }

    private View customTopic() {
        return inputScreen("Usar mi tema", "Escribí el tema que ya usás en tus scripts o en otra tele.",
                Prefs.topic(this), "mi-tema-secreto", false, "Guardar", (t, result) -> {
                    if (!t.matches("[A-Za-z0-9_-]{1,64}")) {
                        result.setTextColor(Ui.WARN);
                        result.setText("Solo letras, números, - y _ (hasta 64).");
                        return false;
                    }
                    result.setTextColor(Ui.MUTED);
                    result.setText("Probando…");
                    checkTopic(t, ok -> {
                        if (!ok) {
                            result.setTextColor(Ui.WARN);
                            result.setText("No pude conectarme. Revisá el wifi y probá de nuevo.");
                            return;
                        }
                        Prefs.setTopic(this, t);
                        ListenerService.restart(this);
                        result.setTextColor(Ui.OK);
                        result.setText("✓ Conectado");
                        ui.postDelayed(() -> go(topicFromHome ? Screen.HOME : Screen.PERMISSION, true), 600);
                    });
                    return true;
                });
    }

    private View permission() {
        LinearLayout l = column();
        l.addView(steps(2));
        l.addView(title("Dejá que aparezca\nsobre otras apps"));
        l.addView(body("Así el aviso se ve aunque estés en YouTube, Netflix o mirando tele. "
                + "En la pantalla que se abre, activá Timbre y volvé con Atrás."));
        permissionState = Ui.text(this, "", 17, Ui.MUTED, true);
        permissionState.setPadding(0, dp(20), 0, 0);
        l.addView(s(permissionState));

        Runnable next = () -> go(Screen.TEST, true);
        if (Overlay.canDraw(this)) {
            permissionState.setTextColor(Ui.OK);
            permissionState.setText("✓ Permiso activado");
            l.addView(buttons(button("Seguir", true, next)));
        } else {
            permissionState.setText("Todavía no está activado.");
            afterPermission = () -> {
                permissionState.setTextColor(Ui.OK);
                permissionState.setText("✓ ¡Listo! Permiso activado");
                ui.postDelayed(next, 800);
            };
            l.addView(buttons(
                    button("Abrir el permiso", true, this::askOverlay),
                    button("Saltear por ahora", false, next)));
            TextView note = Ui.text(this, "Si lo salteás, igual suena y muestra un aviso chico abajo.", 15, Ui.MUTED, false);
            note.setPadding(0, dp(14), 0, 0);
            l.addView(s(note));
        }
        return split(l, preview("Sobre cualquier cosa", "Aparece en una esquina y se va solo."));
    }

    private View test() {
        LinearLayout l = column();
        l.addView(steps(3));
        l.addView(title("Probalo"));
        l.addView(body("Mostrá un aviso de prueba, o mandá uno de verdad desde la compu o el celu:"));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = dp(16);
        l.addView(s(code("curl -d \"Hola\" " + host() + "/" + Prefs.topic(this))), cp);

        LinearLayout wait = row();
        wait.setPadding(0, dp(20), 0, 0);
        View dot = pulseDot(Ui.ACCENT);
        wait.addView(dot);
        TextView waitText = Ui.text(this, "Esperando un aviso…", 17, Ui.MUTED, true);
        waitText.setPadding(dp(12), 0, 0, 0);
        wait.addView(waitText);
        l.addView(s(wait));

        TextView finish = button("Ir al inicio", false, () -> go(Screen.HOME, true));
        l.addView(buttons(
                button("Mostrar aviso de prueba", true, () ->
                        Overlay.show(this, "¡Hola! 👋", "Así se ve un aviso de Timbre.")),
                finish));

        ListenerService.onMessage = (t, m) -> {
            dot.animate().cancel();
            dot.setAlpha(1f);
            ((GradientDrawable) dot.getBackground()).setColor(Ui.OK);
            waitText.setTextColor(Ui.OK);
            waitText.setText("✓ ¡Llegó! «" + t + "»");
            finish.requestFocus();
        };
        Prefs.setOnboarded(this, true);
        return split(l, null);
    }

    // ================= Inicio =================

    private View home() {
        Prefs.setOnboarded(this, true);
        LinearLayout page = column();
        page.setPadding(dp(64), dp(40), dp(64), dp(36));
        glow(page);

        // Encabezado: marca, estado y hora.
        LinearLayout header = row();
        header.addView(Ui.badge(this, 40));
        TextView name = Ui.text(this, "Timbre", 26, Ui.TEXT, true);
        name.setPadding(dp(14), 0, 0, 0);
        header.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout pill = row();
        pill.setBackground(Ui.rounded(Ui.SURFACE, dp(20)));
        pill.setPadding(dp(16), dp(9), dp(18), dp(9));
        statusDot = pulseDot(Ui.MUTED);
        pill.addView(statusDot);
        statusText = Ui.text(this, "", 15, Ui.TEXT, true);
        statusText.setPadding(dp(10), 0, 0, 0);
        pill.addView(statusText);
        header.addView(pill);
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setTextColor(Ui.TEXT);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setPadding(dp(24), 0, 0, 0);
        header.addView(clock);
        page.addView(s(header));

        // Cuerpo: el último aviso en grande, los anteriores al costado.
        LinearLayout main = row();
        main.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mp.topMargin = dp(26);
        page.addView(main, mp);

        LinearLayout hero = column();
        hero.setBackground(Ui.rounded(Ui.SURFACE, dp(24)));
        hero.setPadding(dp(32), dp(28), dp(32), dp(28));
        hero.setGravity(Gravity.CENTER_VERTICAL);
        main.addView(s(hero), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.4f));

        LinearLayout side = column();
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        sp.leftMargin = dp(22);
        main.addView(side, sp);

        fillHome(hero, side, false);
        ListenerService.onMessage = (t, m) -> fillHome(hero, side, true);

        // Acciones.
        TextView probar = button("Probar aviso", true, () ->
                Overlay.show(this, "¡Hola! 👋", "Así se ve un aviso de Timbre."));
        probar.setTag("focus");
        TextView[] bs = {probar,
                button("Tu tema", false, () -> { topicFromHome = true; go(Screen.TOPIC, true); }),
                button("Ajustes", false, () -> go(Screen.SETTINGS, true))};
        LinearLayout actions = row();
        actions.setPadding(0, dp(26), 0, 0);
        for (int i = 0; i < bs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(14);
            actions.addView(bs[i], lp);
        }
        page.addView(s(actions));
        updateStatus();
        return page;
    }

    private void fillHome(LinearLayout hero, LinearLayout side, boolean fresh) {
        hero.removeAllViews();
        side.removeAllViews();
        JSONArray h = Prefs.history(this);

        LinearLayout top = row();
        ImageView bell = Ui.badge(this, 52);
        top.addView(bell);
        TextView label = Ui.text(this, h.length() == 0 ? "TODO TRANQUILO" : "ÚLTIMO AVISO", 13, Ui.ACCENT, true);
        label.setLetterSpacing(0.14f);
        label.setPadding(dp(16), 0, 0, 0);
        top.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(top);

        if (h.length() == 0) {
            TextView t = Ui.text(this, "Sin avisos por ahora", 32, Ui.TEXT, true);
            t.setPadding(0, dp(24), 0, 0);
            hero.addView(t);
            TextView m = Ui.text(this, "Cuando llegue uno, aparece arriba de lo que estés mirando y queda guardado acá.", 17, Ui.MUTED, false);
            m.setPadding(0, dp(10), 0, 0);
            hero.addView(m);
        } else {
            JSONObject o = h.optJSONObject(0);
            TextView t = Ui.text(this, o.optString("t"), 32, Ui.TEXT, true);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(0, dp(24), 0, 0);
            hero.addView(t);
            String msg = o.optString("m");
            if (!msg.isEmpty()) {
                TextView m = Ui.text(this, msg, 18, Ui.MUTED, false);
                m.setMaxLines(3);
                m.setEllipsize(TextUtils.TruncateAt.END);
                m.setPadding(0, dp(10), 0, 0);
                hero.addView(m);
            }
            TextView when = Ui.text(this, Ui.timeAgo(o.optLong("time")), 15, Ui.MUTED, true);
            when.setPadding(0, dp(16), 0, 0);
            hero.addView(when);
        }

        TextView sideLabel = Ui.text(this, h.length() > 1 ? "ANTES" : "PARA MANDAR UNO", 13, Ui.MUTED, true);
        sideLabel.setLetterSpacing(0.14f);
        sideLabel.setPadding(dp(4), dp(6), 0, dp(12));
        side.addView(sideLabel);
        if (h.length() > 1) {
            for (int i = 1; i < Math.min(4, h.length()); i++) {
                JSONObject o = h.optJSONObject(i);
                if (o == null) continue;
                LinearLayout item = column();
                item.setBackground(Ui.rounded(Ui.SURFACE, dp(16)));
                item.setPadding(dp(18), dp(14), dp(18), dp(14));
                LinearLayout r = row();
                TextView t = Ui.text(this, o.optString("t"), 16, Ui.TEXT, true);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView when = Ui.text(this, Ui.timeAgo(o.optLong("time")), 13, Ui.MUTED, false);
                when.setPadding(dp(10), 0, 0, 0);
                r.addView(when);
                item.addView(r);
                String msg = o.optString("m");
                if (!msg.isEmpty()) {
                    TextView m = Ui.text(this, msg, 14, Ui.MUTED, false);
                    m.setSingleLine(true);
                    m.setEllipsize(TextUtils.TruncateAt.END);
                    m.setPadding(0, dp(5), 0, 0);
                    item.addView(m);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(10);
                side.addView(item, lp);
                if (fresh) Ui.fadeIn(item, i * 45L);
            }
        } else {
            LinearLayout tipBox = column();
            tipBox.setBackground(Ui.rounded(Ui.SURFACE, dp(16)));
            tipBox.setPadding(dp(18), dp(16), dp(18), dp(16));
            TextView a = Ui.text(this, "Desde una compu o el celu:", 15, Ui.MUTED, false);
            tipBox.addView(a);
            TextView c = Ui.text(this, "curl -d \"Hola\"\n" + host() + "/" + Prefs.topic(this), 14, Ui.TEXT, false);
            c.setTypeface(Typeface.MONOSPACE);
            c.setPadding(0, dp(10), 0, 0);
            tipBox.addView(c);
            side.addView(tipBox, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        if (fresh) {
            Ui.fadeIn(hero.getChildAt(hero.getChildCount() > 1 ? 1 : 0), 0);
            bell.post(() -> Ui.ring(bell));
        }
    }

    // ================= Ajustes =================

    private View settings() {
        LinearLayout l = column();
        l.setPadding(dp(80), dp(36), dp(80), dp(36));
        TextView t = Ui.text(this, "Ajustes", 30, Ui.TEXT, true);
        l.addView(s(t));

        LinearLayout list = column();
        list.setPadding(0, dp(18), 0, 0);

        List<TextView> rows = new ArrayList<>();
        rows.add(settingRow("Dónde aparece", Prefs.POSITIONS[Prefs.position(this)], v -> {
            int p = (Prefs.position(this) + 1) % Prefs.POSITIONS.length;
            Prefs.setPosition(this, p);
            setRowValue(v, "Dónde aparece", Prefs.POSITIONS[p]);
            Overlay.show(this, "Acá aparece", Prefs.POSITIONS[p]);
        }));
        rows.add(settingRow("Tamaño", Prefs.SIZES[Prefs.size(this)], v -> {
            int z = (Prefs.size(this) + 1) % Prefs.SIZES.length;
            Prefs.setSize(this, z);
            setRowValue(v, "Tamaño", Prefs.SIZES[z]);
            Overlay.show(this, "Así de grande", "Tamaño " + Prefs.SIZES[z].toLowerCase());
        }));
        rows.add(settingRow("Cuánto dura", Prefs.seconds(this) + " segundos", v -> {
            int cur = Prefs.seconds(this), next = Prefs.DURATIONS[0];
            for (int i = 0; i < Prefs.DURATIONS.length; i++)
                if (Prefs.DURATIONS[i] == cur) next = Prefs.DURATIONS[(i + 1) % Prefs.DURATIONS.length];
            Prefs.setSeconds(this, next);
            setRowValue(v, "Cuánto dura", next + " segundos");
        }));
        rows.add(settingRow("Sonido", Prefs.sound(this) ? "Sí" : "No", v -> {
            boolean on = !Prefs.sound(this);
            Prefs.setSound(this, on);
            setRowValue(v, "Sonido", on ? "Sí" : "No");
        }));
        rows.add(settingRow("Tema", Prefs.topic(this), v -> { topicFromHome = true; go(Screen.TOPIC, true); }));
        rows.add(settingRow("Servidor", host(), v -> go(Screen.SERVER, true)));
        rows.add(settingRow("Token de acceso", Prefs.token(this).isEmpty() ? "Sin token" : "Configurado",
                v -> go(Screen.TOKEN, true)));
        rows.get(0).setTag("focus");
        for (int i = 0; i < rows.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(660), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(8);
            list.addView(s(rows.get(i)), lp);
        }
        l.addView(list);
        TextView hint = Ui.text(this, "OK cambia cada opción · Atrás para volver · Timbre no junta datos.", 14, Ui.MUTED, false);
        hint.setPadding(0, dp(22), 0, 0);
        l.addView(s(hint));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        glow(sv);
        sv.addView(l);
        return sv;
    }

    private interface RowAction { void run(TextView v); }

    private TextView settingRow(String label, String value, RowAction a) {
        TextView[] ref = new TextView[1];
        ref[0] = button("", false, () -> a.run(ref[0]));
        ref[0].setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        ref[0].setPadding(dp(24), dp(13), dp(24), dp(13));
        ref[0].setEllipsize(TextUtils.TruncateAt.END);
        setRowValue(ref[0], label, value);
        return ref[0];
    }

    private void setRowValue(TextView v, String label, String value) {
        SpannableStringBuilder sb = new SpannableStringBuilder(label + "    ");
        int start = sb.length();
        sb.append(value).append("  ›");
        sb.setSpan(new ForegroundColorSpan(Ui.MUTED), start, sb.length(), 0);
        v.setText(sb);
    }

    private View serverScreen() {
        return inputScreen("Servidor", "Dejalo en ntfy.sh, o poné la dirección de tu propio servidor ntfy "
                        + "para que tus avisos no pasen por un servicio público.",
                Prefs.server(this), Prefs.DEFAULT_SERVER, false, "Guardar", (v, result) -> {
                    String url = v.isEmpty() ? Prefs.DEFAULT_SERVER : v;
                    if (!url.startsWith("https://")) url = "https://" + url.replaceFirst("^http://", "");
                    Prefs.setServer(this, url);
                    ListenerService.restart(this);
                    go(Screen.SETTINGS, false);
                    return true;
                });
    }

    private View tokenScreen() {
        return inputScreen("Token de acceso", "Solo si tu servidor ntfy pide usuario. Dejalo vacío si usás ntfy.sh sin cuenta.",
                Prefs.token(this), "tk_…", true, "Guardar", (v, result) -> {
                    Prefs.setToken(this, v);
                    ListenerService.restart(this);
                    go(Screen.SETTINGS, false);
                    return true;
                });
    }

    // ================= Lógica =================

    private void shake(View v) {
        if (!Ui.motionEnabled()) return;
        ObjectAnimator a = ObjectAnimator.ofFloat(v, "translationX", 0, dp(10), -dp(8), dp(6), -dp(3), 0);
        a.setDuration(360);
        a.start();
    }

    private interface Result { void done(boolean ok); }

    private void checkTopic(String topic, Result r) {
        new Thread(() -> {
            boolean ok = false;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(Prefs.server(this) + "/"
                        + URLEncoder.encode(topic, "UTF-8") + "/json?poll=1&since=1s").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String token = Prefs.token(this);
                if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
                ok = c.getResponseCode() == 200;
                c.disconnect();
            } catch (Exception ignored) {}
            final boolean res = ok;
            ui.post(() -> r.done(res));
        }).start();
    }

    private void askOverlay() {
        if (Overlay.canDraw(this)) return;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (ActivityNotFoundException e2) {
                if (permissionState != null) {
                    permissionState.setTextColor(Ui.WARN);
                    permissionState.setText("Esta tele esconde ese permiso. Mirá \"Si no aparece el permiso\" en el README.");
                }
            }
        }
    }

    private void updateStatus() {
        if (statusText == null || statusDot == null) return;
        boolean ok = ListenerService.connected;
        statusText.setText(ok ? "Escuchando" : ListenerService.status);
        ((GradientDrawable) statusDot.getBackground()).setColor(ok ? Ui.OK : Ui.WARN);
    }
}
