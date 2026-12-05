package ar.claude.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** La tarjeta del aviso. Se usa en la tele (overlay) y como vista previa en la app. */
final class Card {
    final FrameLayout root;
    final View progress;

    Card(Context c, String title, String message, String meta) { this(c, title, message, meta, 1f); }

    /** k = escala de la tarjeta (1 = mediano). */
    Card(Context c, String title, String message, String meta, float k) {
        root = new FrameLayout(c);
        GradientDrawable bg = Ui.rounded(Color.argb(242, 30, 29, 27), Ui.dp(c, 20 * k));
        bg.setStroke(Ui.dp(c, 1), Color.argb(40, 255, 255, 255));
        root.setBackground(bg);
        if (Build.VERSION.SDK_INT >= 21) {
            root.setElevation(Ui.dp(c, 16 * k));
            root.setClipToOutline(true);
        }

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(c, 20 * k), Ui.dp(c, 18 * k), Ui.dp(c, 24 * k), Ui.dp(c, 22 * k));

        TextView badge = Ui.badge(c, Math.round(44 * k));
        row.addView(badge);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(c, 16 * k), 0, 0, 0);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView m = Ui.text(c, meta.toUpperCase(), 11 * k, Ui.ACCENT, true);
        m.setLetterSpacing(0.12f);
        col.addView(m);

        TextView t = Ui.text(c, title, 20 * k, Ui.TEXT, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, Ui.dp(c, 6 * k), 0, 0);
        col.addView(t);

        if (message != null && !message.isEmpty() && !message.equals(title)) {
            TextView body = Ui.text(c, message, 15 * k, Ui.MUTED, false);
            body.setMaxLines(k < 1 ? 2 : 3);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setPadding(0, Ui.dp(c, 5 * k), 0, 0);
            col.addView(body);
        }
        root.addView(row);

        // Barra de tiempo restante, abajo de todo.
        progress = new View(c);
        progress.setBackgroundColor(Ui.ACCENT);
        progress.setAlpha(0.85f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Math.max(2, Ui.dp(c, 3 * k)), Gravity.BOTTOM);
        root.addView(progress, lp);
        progress.setPivotX(0);
    }
}
