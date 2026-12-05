package ar.claude.tv;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Onboarding en 3 pasos, pantalla principal y ajustes. Pensado para el control remoto. */
public class MainActivity extends Activity {
    private enum Screen { WELCOME, CONNECT, PERMISSION, TEST, HOME, SETTINGS }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout holder;
    private View currentView;
    private Screen screen;
    private boolean connectFromSettings;

    // Vistas que se actualizan solas.
    private TextView statusText;
    private View statusDot;
    private LinearLayout historyList;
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
        if (!Prefs.topic(this).isEmpty()) ListenerService.start(this);
        go(Prefs.onboarded(this) ? Screen.HOME : Screen.WELCOME, true);
    }

    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onDestroy() { ListenerService.onMessage = null; super.onDestroy(); }

    @Override
    public void onBackPressed() {
        switch (screen) {
            case CONNECT: go(connectFromSettings ? Screen.SETTINGS : Screen.WELCOME, false); break;
            case PERMISSION: go(Screen.CONNECT, false); break;
            case TEST: go(Screen.PERMISSION, false); break;
            case SETTINGS: go(Screen.HOME, false); break;
            default: super.onBackPressed();
        }
    }

    // ---------- Navegación ----------

    private void go(Screen s, boolean forward) {
        screen = s;
        ListenerService.onMessage = null;
        statusText = null; statusDot = null; historyList = null; permissionState = null; afterPermission = null;
        View next;
        switch (s) {
            case WELCOME: next = welcome(); break;
            case CONNECT: next = connect(); break;
            case PERMISSION: next = permission(); break;
            case TEST: next = test(); break;
            case SETTINGS: next = settings(); break;
            default: next = home();
        }
        swap(next, forward);
    }

    /** Transición entre pantallas: la vieja se va rápido, la nueva entra escalonada. */
    private void swap(View next, boolean forward) {
        final View old = currentView;
        currentView = next;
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
        stagger(next, old == null ? 0 : 90);
        ui.post(() -> {
            View f = next.findViewWithTag("focus");
            if (f != null) f.requestFocus();
        });
    }

    /** Los bloques marcados con tag "s" aparecen uno detrás de otro. */
    private void stagger(View root, long base) {
        java.util.ArrayList<View> items = new java.util.ArrayList<>();
        collect(root, items);
        for (int i = 0; i < items.size(); i++) Ui.fadeIn(items.get(i), base + i * 55L);
    }

    private void collect(View v, java.util.List<View> out) {
        if ("s".equals(v.getTag(R.id.stagger))) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    private <T extends View> T s(T v) { v.setTag(R.id.stagger, "s"); return v; }

    // ---------- Piezas ----------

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

    /** Pantalla con margen seguro de tele: texto a la izquierda, visual a la derecha. */
    private LinearLayout split(View left, View right) {
        LinearLayout r = row();
        r.setPadding(dp(80), dp(56), dp(80), dp(56));
        r.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f));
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
        TextView v = Ui.text(this, t, 40, Ui.TEXT, true);
        v.setPadding(0, dp(20), 0, 0);
        v.setLineSpacing(0, 1.05f);
        return s(v);
    }

    private TextView body(CharSequence t) {
        TextView v = Ui.text(this, t, 19, Ui.MUTED, false);
        v.setPadding(0, dp(16), 0, 0);
        v.setMaxWidth(dp(560));
        return s(v);
    }

    /** Botón para el control remoto: el foco se nota (escala + borde), el clic da feedback. */
    private TextView button(String label, boolean primary, Runnable action) {
        TextView b = Ui.text(this, label, 19, primary ? Color.WHITE : Ui.TEXT, true);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(28), dp(16), dp(28), dp(16));
        int base = primary ? Ui.ACCENT : Ui.SURFACE;
        GradientDrawable normal = Ui.rounded(base, dp(14));
        GradientDrawable focused = Ui.rounded(primary ? Ui.ACCENT : Ui.SURFACE_HI, dp(14));
        focused.setStroke(dp(3), Ui.TEXT);
        b.setBackground(normal);
        b.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? focused : normal);
            float s = has ? 1.05f : 1f;
            if (Ui.motionEnabled()) {
                v.animate().scaleX(s).scaleY(s).setDuration(160).setInterpolator(Ui.EASE_OUT).start();
            } else { v.setScaleX(s); v.setScaleY(s); }
        });
        b.setOnClickListener(v -> {
            if (Ui.motionEnabled()) {
                float s = v.isFocused() ? 1.05f : 1f;
                v.animate().scaleX(s * 0.95f).scaleY(s * 0.95f).setDuration(90).setInterpolator(Ui.EASE_OUT)
                        .withEndAction(() -> v.animate().scaleX(s).scaleY(s).setDuration(160).start()).start();
            }
            action.run();
        });
        return b;
    }

    private LinearLayout buttons(TextView... bs) {
        LinearLayout r = row();
        r.setPadding(0, dp(36), 0, 0);
        r.setClipChildren(false);
        for (int i = 0; i < bs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(16);
            r.addView(bs[i], lp);
        }
        if (bs.length > 0) bs[0].setTag("focus");
        return s(r);
    }

    private View preview(String title, String message) {
        Card c = new Card(this, title, message, "Claude · ahora");
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(24), dp(24), dp(24), dp(24));
        wrap.setClipToPadding(false);
        wrap.addView(c.root, new FrameLayout.LayoutParams(dp(440), ViewGroup.LayoutParams.WRAP_CONTENT));
        // Vista previa: entra como lo hará en la tele, un instante después de la pantalla.
        if (Ui.motionEnabled()) {
            c.root.setAlpha(0f);
            c.root.setTranslationX(dp(40));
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
        TextView v = Ui.text(this, t, 16, Ui.TEXT, false);
        v.setTypeface(Typeface.MONOSPACE);
        v.setBackground(Ui.rounded(Ui.SURFACE, dp(10)));
        v.setPadding(dp(16), dp(12), dp(16), dp(12));
        return v;
    }

    // ---------- Pantallas ----------

    private View welcome() {
        LinearLayout l = column();
        l.addView(s(Ui.badge(this, 56)));
        l.addView(title("Los avisos de Claude,\nen tu tele"));
        l.addView(body("Cuando Claude termina una tarea o te responde, aparece un aviso "
                + "como este encima de lo que estés mirando, con un sonido suave."));
        l.addView(body("Lo configurás en tres pasos, en un minuto."));
        l.addView(buttons(button("Empezar", true, () -> go(Screen.CONNECT, true))));
        return split(l, preview("Claude terminó ✅", "aquiles: Listo, publiqué la carta nueva."));
    }

    private View connect() {
        LinearLayout l = column();
        if (!connectFromSettings) l.addView(steps(1));
        l.addView(title("Conectá tu tema"));
        l.addView(body("Escribí el tema de ntfy (el mismo que NTFY_TOPIC). "
                + "Es como una contraseña: solo vos lo sabés."));

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(Prefs.topic(this));
        input.setHint("claude-tv-…");
        input.setHintTextColor(Ui.MUTED);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setPadding(dp(20), dp(16), dp(20), dp(16));
        GradientDrawable in = Ui.rounded(Ui.SURFACE, dp(14));
        GradientDrawable inFocus = Ui.rounded(Ui.SURFACE_HI, dp(14));
        inFocus.setStroke(dp(3), Ui.ACCENT);
        input.setBackground(in);
        input.setOnFocusChangeListener((v, has) -> v.setBackground(has ? inFocus : in));
        input.setTag("focus");
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(560), ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.topMargin = dp(28);
        l.addView(s(input), ip);

        TextView tip = Ui.text(this, "Truco: en el celu abrí la app Google TV, tocá el teclado ⌨ y pegá el tema.", 15, Ui.MUTED, false);
        tip.setPadding(0, dp(12), 0, 0);
        l.addView(s(tip));

        TextView result = Ui.text(this, "", 17, Ui.MUTED, true);
        result.setPadding(0, dp(20), 0, 0);
        l.addView(result);

        TextView go = button(connectFromSettings ? "Guardar" : "Conectar", true, () -> {
            String t = input.getText().toString().trim();
            if (!t.matches("[A-Za-z0-9_-]{1,64}")) {
                result.setTextColor(Ui.WARN);
                result.setText("El tema solo puede tener letras, números, - y _.");
                shake(input);
                return;
            }
            result.setTextColor(Ui.MUTED);
            result.setText("Probando la conexión…");
            checkTopic(t, ok -> {
                if (!ok) {
                    result.setTextColor(Ui.WARN);
                    result.setText("No pude conectarme. Revisá el wifi de la tele y probá de nuevo.");
                    return;
                }
                Prefs.setTopic(this, t);
                ListenerService.restart(this);
                result.setTextColor(Ui.OK);
                result.setText("✓ Conectado");
                ui.postDelayed(() -> go(connectFromSettings ? Screen.SETTINGS : Screen.PERMISSION, true), 650);
            });
        });
        input.setOnEditorActionListener((v, id, e) -> { go.performClick(); return true; });
        l.addView(buttons(go));
        return split(l, null);
    }

    private View permission() {
        LinearLayout l = column();
        l.addView(steps(2));
        l.addView(title("Dejá que aparezca\nsobre otras apps"));
        l.addView(body("Así el aviso se ve aunque estés en YouTube, Netflix o mirando tele. "
                + "En la pantalla que se abre, activá Claude TV y volvé con el botón Atrás."));
        permissionState = Ui.text(this, "", 18, Ui.MUTED, true);
        permissionState.setPadding(0, dp(24), 0, 0);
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
                    button("Saltear", false, next)));
            TextView note = Ui.text(this, "Si lo salteás, igual suena y muestra un aviso chico abajo.", 15, Ui.MUTED, false);
            note.setPadding(0, dp(16), 0, 0);
            l.addView(s(note));
        }
        return split(l, preview("Sobre cualquier cosa", "El aviso aparece arriba a la derecha y se va solo."));
    }

    private View test() {
        LinearLayout l = column();
        l.addView(steps(3));
        l.addView(title("Probalo"));
        l.addView(body("Mostrá un aviso de prueba acá, o mandá uno de verdad desde la compu o el celu:"));
        TextView cmd = code("curl -d \"Hola\" ntfy.sh/" + Prefs.topic(this));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = dp(16);
        l.addView(s(cmd), cp);

        LinearLayout wait = row();
        wait.setPadding(0, dp(24), 0, 0);
        View dot = pulseDot(Ui.ACCENT);
        wait.addView(dot);
        TextView waitText = Ui.text(this, "Esperando un aviso…", 18, Ui.MUTED, true);
        waitText.setPadding(dp(12), 0, 0, 0);
        wait.addView(waitText);
        l.addView(s(wait));

        TextView finish = button("Terminar", false, () -> go(Screen.HOME, true));
        l.addView(buttons(
                button("Mostrar aviso de prueba", true, () ->
                        Overlay.show(this, "Claude terminó ✅", "Así se ve el aviso en tu tele.")),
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

    private View home() {
        Prefs.setOnboarded(this, true);
        LinearLayout page = column();
        page.setPadding(dp(80), dp(48), dp(80), dp(40));

        LinearLayout header = row();
        header.addView(Ui.badge(this, 44));
        TextView name = Ui.text(this, "Claude TV", 30, Ui.TEXT, true);
        name.setPadding(dp(16), 0, 0, 0);
        header.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout pill = row();
        pill.setBackground(Ui.rounded(Ui.SURFACE, dp(20)));
        pill.setPadding(dp(16), dp(10), dp(18), dp(10));
        statusDot = pulseDot(Ui.MUTED);
        pill.addView(statusDot);
        statusText = Ui.text(this, "", 16, Ui.TEXT, true);
        statusText.setPadding(dp(10), 0, 0, 0);
        pill.addView(statusText);
        header.addView(pill);
        page.addView(s(header));

        LinearLayout cols = row();
        cols.setGravity(Gravity.TOP);
        cols.setPadding(0, dp(40), 0, 0);

        LinearLayout actions = column();
        actions.setClipChildren(false);
        TextView t1 = button("Probar aviso", true, () ->
                Overlay.show(this, "Claude terminó ✅", "Así se ve el aviso en tu tele."));
        t1.setTag("focus");
        TextView[] bs = {t1,
                button("Ajustes", false, () -> go(Screen.SETTINGS, true)),
                button("Configurar de nuevo", false, () -> { connectFromSettings = false; go(Screen.WELCOME, true); })};
        for (int i = 0; i < bs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(14);
            actions.addView(s(bs[i]), lp);
        }
        cols.addView(actions);

        LinearLayout right = column();
        right.setPadding(dp(56), 0, 0, 0);
        TextView h = Ui.text(this, "ÚLTIMOS AVISOS", 13, Ui.MUTED, true);
        h.setLetterSpacing(0.14f);
        right.addView(s(h));
        historyList = column();
        historyList.setPadding(0, dp(12), 0, 0);
        right.addView(historyList);
        cols.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        page.addView(cols);

        fillHistory();
        ListenerService.onMessage = (t, m) -> fillHistory();
        updateStatus();
        return page;
    }

    private void fillHistory() {
        if (historyList == null) return;
        historyList.removeAllViews();
        JSONArray h = Prefs.history(this);
        if (h.length() == 0) {
            TextView e = Ui.text(this, "Todavía no llegó ningún aviso.\nCuando Claude termine una tarea, lo vas a ver acá.", 17, Ui.MUTED, false);
            historyList.addView(s(e));
            return;
        }
        for (int i = 0; i < Math.min(5, h.length()); i++) {
            JSONObject o = h.optJSONObject(i);
            if (o == null) continue;
            LinearLayout item = column();
            item.setBackground(Ui.rounded(Ui.SURFACE, dp(14)));
            item.setPadding(dp(20), dp(14), dp(20), dp(16));
            LinearLayout top = row();
            TextView t = Ui.text(this, o.optString("t"), 18, Ui.TEXT, true);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(Ui.text(this, Ui.timeAgo(o.optLong("time")), 14, Ui.MUTED, false));
            item.addView(top);
            String m = o.optString("m");
            if (!m.isEmpty()) {
                TextView mv = Ui.text(this, m, 15, Ui.MUTED, false);
                mv.setMaxLines(2);
                mv.setEllipsize(TextUtils.TruncateAt.END);
                mv.setPadding(0, dp(6), 0, 0);
                item.addView(mv);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            historyList.addView(item, lp);
            Ui.fadeIn(item, i * 45L);
        }
    }

    private View settings() {
        LinearLayout l = column();
        l.setPadding(dp(80), dp(48), dp(80), dp(40));
        TextView t = Ui.text(this, "Ajustes", 36, Ui.TEXT, true);
        l.addView(s(t));

        LinearLayout list = column();
        list.setPadding(0, dp(28), 0, 0);
        list.setClipChildren(false);

        TextView[] rows = new TextView[5];
        rows[0] = settingRow("Dónde aparece", Prefs.POSITIONS[Prefs.position(this)], v -> {
            int p = (Prefs.position(this) + 1) % Prefs.POSITIONS.length;
            Prefs.setPosition(this, p);
            setRowValue(v, "Dónde aparece", Prefs.POSITIONS[p]);
            Overlay.show(this, "Acá aparece", Prefs.POSITIONS[p]);
        });
        rows[4] = settingRow("Tamaño", Prefs.SIZES[Prefs.size(this)], v -> {
            int z = (Prefs.size(this) + 1) % Prefs.SIZES.length;
            Prefs.setSize(this, z);
            setRowValue(v, "Tamaño", Prefs.SIZES[z]);
            Overlay.show(this, "Así de grande", "Tamaño " + Prefs.SIZES[z].toLowerCase());
        });
        rows[1] = settingRow("Cuánto dura", Prefs.seconds(this) + " segundos", v -> {
            int cur = Prefs.seconds(this), next = Prefs.DURATIONS[0];
            for (int i = 0; i < Prefs.DURATIONS.length; i++)
                if (Prefs.DURATIONS[i] == cur) next = Prefs.DURATIONS[(i + 1) % Prefs.DURATIONS.length];
            Prefs.setSeconds(this, next);
            setRowValue(v, "Cuánto dura", next + " segundos");
        });
        rows[2] = settingRow("Sonido", Prefs.sound(this) ? "Sí" : "No", v -> {
            boolean on = !Prefs.sound(this);
            Prefs.setSound(this, on);
            setRowValue(v, "Sonido", on ? "Sí" : "No");
        });
        rows[3] = settingRow("Tema", Prefs.topic(this), v -> { connectFromSettings = true; go(Screen.CONNECT, true); });
        rows = new TextView[]{rows[0], rows[4], rows[1], rows[2], rows[3]};
        rows[0].setTag("focus");
        for (int i = 0; i < rows.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(640), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(10);
            list.addView(s(rows[i]), lp);
        }
        l.addView(list);
        TextView hint = Ui.text(this, "Apretá OK para cambiar cada opción. Atrás para volver.", 15, Ui.MUTED, false);
        hint.setPadding(0, dp(24), 0, 0);
        l.addView(s(hint));
        return l;
    }

    private interface RowAction { void run(TextView v); }

    private TextView settingRow(String label, String value, RowAction a) {
        TextView[] ref = new TextView[1];
        ref[0] = button("", false, () -> a.run(ref[0]));
        ref[0].setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        ref[0].setPadding(dp(24), dp(18), dp(24), dp(18));
        setRowValue(ref[0], label, value);
        return ref[0];
    }

    private void setRowValue(TextView v, String label, String value) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(label + "    ");
        int start = sb.length();
        sb.append(value).append("  ›");
        sb.setSpan(new android.text.style.ForegroundColorSpan(Ui.MUTED), start, sb.length(), 0);
        v.setText(sb);
    }

    // ---------- Lógica ----------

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
                    permissionState.setText("Esta tele esconde ese permiso. Se puede dar una vez desde la compu: "
                            + "mirá \"Si no aparece el permiso\" en el README.");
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
