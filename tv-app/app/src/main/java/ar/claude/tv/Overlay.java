package ar.claude.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Muestra el cartel encima de cualquier app y hace sonar la campanita. */
final class Overlay {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static View current;
    private static Runnable hideTask;

    static boolean canDraw(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    static void show(Context ctx, String title, String message) {
        final Context c = ctx.getApplicationContext();
        MAIN.post(() -> {
            playChime(c);
            if (!canDraw(c)) {
                // Sin permiso de ventana: al menos un aviso corto en pantalla.
                Toast.makeText(c, title + "\n" + message, Toast.LENGTH_LONG).show();
                return;
            }
            try {
                showWindow(c, title, message);
            } catch (Exception e) {
                Toast.makeText(c, title + "\n" + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    private static void showWindow(Context c, String title, String message) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        hide(wm);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 22), dp(c, 16), dp(c, 22), dp(c, 18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(235, 24, 24, 27));
        bg.setCornerRadius(dp(c, 16));
        bg.setStroke(dp(c, 3), Color.rgb(217, 119, 87));
        box.setBackground(bg);

        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(t);

        if (message != null && !message.isEmpty() && !message.equals(title)) {
            TextView m = new TextView(c);
            m.setText(message);
            m.setTextColor(Color.rgb(228, 228, 231));
            m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            m.setMaxLines(4);
            m.setEllipsize(TextUtils.TruncateAt.END);
            m.setPadding(0, dp(c, 6), 0, 0);
            box.addView(m);
        }

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(c, 460), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = dp(c, 32);
        lp.y = dp(c, 32);

        box.setAlpha(0f);
        box.setTranslationX(dp(c, 40));
        wm.addView(box, lp);
        box.animate().alpha(1f).translationX(0).setDuration(250).start();
        current = box;

        hideTask = () -> hide(wm);
        MAIN.postDelayed(hideTask, Prefs.seconds(c) * 1000L);
    }

    private static void hide(WindowManager wm) {
        if (hideTask != null) MAIN.removeCallbacks(hideTask);
        hideTask = null;
        if (current != null) {
            try { wm.removeView(current); } catch (Exception ignored) {}
            current = null;
        }
    }

    private static void playChime(Context c) {
        try {
            MediaPlayer mp = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= 21) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
            }
            mp.setDataSource(c, android.net.Uri.parse(
                    "android.resource://" + c.getPackageName() + "/" + R.raw.chime));
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.prepare();
            mp.start();
        } catch (Exception ignored) {}
    }

    private Overlay() {}
}
