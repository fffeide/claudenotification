package app.timbre.tv;

import android.animation.LayoutTransition;
import android.content.Context;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Muestra los avisos encima de cualquier app.
 * Hasta 3 tarjetas apiladas; la más nueva arriba, las demás se reacomodan con animación.
 */
final class Overlay {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_CARDS = 3;
    private static final long ENTER_MS = 420, EXIT_MS = 220, RESTACK_MS = 320;

    private static LinearLayout stack;
    private static int stackPosition = -1;
    private static int stackSize = -1;
    private static final List<Card> cards = new ArrayList<>();

    static boolean canDraw(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    static void show(Context ctx, String title, String message) {
        final Context c = ctx.getApplicationContext();
        MAIN.post(() -> {
            if (Prefs.sound(c)) playChime(c);
            if (!canDraw(c)) {
                android.util.Log.w("Timbre", "Sin permiso para mostrarse sobre otras apps");
                Toast.makeText(c, title + (message.isEmpty() ? "" : "\n" + message), Toast.LENGTH_LONG).show();
                return;
            }
            try {
                add(c, title, message);
            } catch (Exception e) {
                android.util.Log.w("Timbre", "No pude mostrar el cartel", e);
                Toast.makeText(c, title + "\n" + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static boolean fromLeft(Context c) { return Prefs.position(c) == 1; }

    private static void ensureStack(Context c) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        int pos = Prefs.position(c);
        if (stack != null && pos == stackPosition && Prefs.size(c) == stackSize) return;
        if (stack != null) { try { wm.removeView(stack); } catch (Exception ignored) {} cards.clear(); }

        stack = new LinearLayout(c);
        stack.setOrientation(LinearLayout.VERTICAL);
        // Margen para que la sombra no se corte y respetar el área segura de la tele.
        int pad = Ui.dp(c, 16);
        stack.setPadding(pad, pad, pad, pad);
        stack.setClipToPadding(false);
        stack.setClipChildren(false);

        // Las tarjetas que ya estaban se deslizan a su nuevo lugar.
        LayoutTransition lt = new LayoutTransition();
        lt.disableTransitionType(LayoutTransition.APPEARING);
        lt.disableTransitionType(LayoutTransition.DISAPPEARING);
        lt.setDuration(LayoutTransition.CHANGE_APPEARING, RESTACK_MS);
        lt.setDuration(LayoutTransition.CHANGE_DISAPPEARING, RESTACK_MS);
        lt.setInterpolator(LayoutTransition.CHANGE_APPEARING, Ui.EASE_IN_OUT);
        lt.setInterpolator(LayoutTransition.CHANGE_DISAPPEARING, Ui.EASE_IN_OUT);
        lt.setStartDelay(LayoutTransition.CHANGE_APPEARING, 0);
        lt.setStartDelay(LayoutTransition.CHANGE_DISAPPEARING, 0);
        stack.setLayoutTransition(lt);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                Math.round(Ui.dp(c, 480) * Prefs.scale(c)), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        int vertical = pos == 2 ? Gravity.BOTTOM : Gravity.TOP;
        lp.gravity = vertical | (pos == 1 ? Gravity.START : Gravity.END);
        lp.x = Ui.dp(c, 12);
        lp.y = Ui.dp(c, 12);
        wm.addView(stack, lp);
        stackPosition = pos;
        stackSize = Prefs.size(c);
    }

    private static void add(Context c, String title, String message) {
        ensureStack(c);
        Card card = new Card(c, title, message, "Timbre · ahora", Prefs.scale(c));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(c, 8);

        // Abajo a la derecha la pila crece hacia arriba: el más nuevo va al final.
        boolean bottom = Prefs.position(c) == 2;
        stack.addView(card.root, bottom ? stack.getChildCount() : 0, lp);
        cards.add(card);
        if (cards.size() > MAX_CARDS) dismiss(c, cards.get(0));

        float side = Ui.dp(c, 32) * (fromLeft(c) ? -1 : 1);
        long total = Prefs.seconds(c) * 1000L;
        if (Ui.motionEnabled()) {
            // Entra deslizándose desde el borde, sin aparecer "de la nada".
            card.root.setAlpha(0f);
            card.root.setTranslationX(side);
            card.root.setScaleX(0.96f);
            card.root.setScaleY(0.96f);
            card.root.animate().alpha(1f).translationX(0).scaleX(1f).scaleY(1f)
                    .setDuration(ENTER_MS).setInterpolator(Ui.EASE_OUT).start();
            // La barra se vacía a ritmo constante: muestra cuánto falta.
            card.progress.animate().scaleX(0f).setStartDelay(ENTER_MS)
                    .setDuration(Math.max(0, total - ENTER_MS)).setInterpolator(new LinearInterpolator()).start();
        } else {
            card.progress.setVisibility(View.GONE);
        }
        MAIN.postDelayed(() -> dismiss(c, card), total);
    }

    private static void dismiss(Context c, Card card) {
        if (!cards.remove(card)) return;
        float side = Ui.dp(c, 32) * (fromLeft(c) ? -1 : 1);
        Runnable remove = () -> {
            if (stack == null) return;
            stack.removeView(card.root);
            if (cards.isEmpty()) {
                WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
                MAIN.postDelayed(() -> {
                    if (cards.isEmpty() && stack != null) {
                        try { wm.removeView(stack); } catch (Exception ignored) {}
                        stack = null;
                        stackPosition = -1;
                    }
                }, RESTACK_MS);
            }
        };
        if (!Ui.motionEnabled()) { remove.run(); return; }
        // Sale por el mismo lado por el que entró, y más rápido.
        card.progress.animate().cancel();
        card.root.animate().alpha(0f).translationX(side).scaleX(0.98f).scaleY(0.98f)
                .setDuration(EXIT_MS).setInterpolator(Ui.EASE_OUT)
                .withEndAction(remove).start();
    }

    private static void playChime(Context c) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(c, android.net.Uri.parse(
                    "android.resource://" + c.getPackageName() + "/" + R.raw.chime));
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.prepare();
            mp.start();
        } catch (Exception ignored) {}
    }

    private Overlay() {}
}
