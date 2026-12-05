package app.timbre.tv;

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
    // Paleta de Timbre: noche cálida con dorado de campana. Se lee bien de lejos.
    static final int BG = Color.rgb(15, 16, 19);
    static final int SURFACE = Color.rgb(28, 29, 34);
    static final int SURFACE_HI = Color.rgb(40, 41, 48);
    static final int ACCENT = Color.rgb(255, 181, 71);
    static final int ACCENT_DEEP = Color.rgb(240, 128, 36);
    static final int ON_ACCENT = Color.rgb(27, 19, 6);
    static final int TEXT = Color.rgb(247, 245, 240);
    static final int MUTED = Color.rgb(155, 154, 163);
    static final int OK = Color.rgb(111, 211, 154);
    static final int WARN = Color.rgb(255, 143, 107);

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

    /** Ícono de Timbre (la campanita). */
    static android.widget.ImageView badge(Context c, int sizeDp) {
        android.widget.ImageView b = new android.widget.ImageView(c);
        b.setImageResource(R.mipmap.ic_launcher);
        b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        b.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return b;
    }

    /** Hamaca de campana: un vaivén corto que se amortigua. Solo en momentos puntuales. */
    static void ring(View v) {
        if (!motionEnabled()) return;
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() * 0.15f);
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(
                v, "rotation", 0f, -16f, 13f, -9f, 6f, -3f, 0f);
        a.setDuration(800);
        a.setInterpolator(new android.view.animation.LinearInterpolator());
        a.start();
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
