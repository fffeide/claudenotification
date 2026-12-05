package ar.claude.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/** Colores, tipografía, curvas y piezas comunes de la interfaz. */
final class Ui {
    // Paleta cálida, pensada para verse bien de lejos y en pantallas oscuras.
    static final int BG = Color.rgb(20, 20, 19);
    static final int SURFACE = Color.rgb(36, 35, 33);
    static final int SURFACE_HI = Color.rgb(48, 46, 43);
    static final int ACCENT = Color.rgb(217, 119, 87);
    static final int TEXT = Color.rgb(250, 249, 245);
    static final int MUTED = Color.rgb(168, 162, 158);
    static final int OK = Color.rgb(120, 196, 132);
    static final int WARN = Color.rgb(232, 178, 92);

    /** Salida fuerte: arranca rápido y frena suave. Para entradas y feedback. */
    static final Interpolator EASE_OUT = new PathInterpolator(0.23f, 1f, 0.32f, 1f);
    /** Para cosas que se mueven dentro de la pantalla (reacomodo de la pila). */
    static final Interpolator EASE_IN_OUT = new PathInterpolator(0.77f, 0f, 0.175f, 1f);

    static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    /** Respeta "Quitar animaciones" de la tele. */
    static boolean motionEnabled() {
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Ícono de la marca: círculo de color con un destello. */
    static TextView badge(Context c, int sizeDp) {
        TextView b = new TextView(c);
        b.setText("✳");
        b.setGravity(Gravity.CENTER);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(c, sizeDp) * 0.5f);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(ACCENT);
        b.setBackground(d);
        b.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return b;
    }

    static String timeAgo(long epochSeconds) {
        long s = Math.max(0, System.currentTimeMillis() / 1000 - epochSeconds);
        if (s < 60) return "ahora";
        if (s < 3600) return "hace " + (s / 60) + " min";
        if (s < 86400) return "hace " + (s / 3600) + " h";
        return "hace " + (s / 86400) + " d";
    }

    static void fadeIn(View v, long delay) {
        if (!motionEnabled()) { v.setAlpha(1f); return; }
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 12));
        v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(320)
                .setInterpolator(EASE_OUT).start();
    }

    private Ui() {}
}
