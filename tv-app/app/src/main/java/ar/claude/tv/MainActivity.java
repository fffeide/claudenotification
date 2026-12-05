package ar.claude.tv;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Pantalla de configuración: tema, permiso de ventana y prueba. */
public class MainActivity extends Activity {
    private EditText topic, server;
    private TextView status;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() { updateStatus(); ui.postDelayed(this, 1000); }
    };

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(48), dp(32), dp(48), dp(32));
        col.setBackgroundColor(Color.rgb(24, 24, 27));

        col.addView(text("Claude TV", 30, Color.rgb(217, 119, 87)));
        col.addView(text("Muestra un cartel con sonido encima de lo que estés mirando "
                + "cada vez que llega un aviso a tu tema de ntfy.", 16, Color.LTGRAY));

        col.addView(text("Tema de ntfy", 16, Color.WHITE));
        topic = new EditText(this);
        topic.setSingleLine(true);
        topic.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        topic.setText(Prefs.topic(this));
        topic.setHint("claude-tv-…");
        col.addView(topic);

        col.addView(text("Servidor (dejalo así)", 14, Color.GRAY));
        server = new EditText(this);
        server.setSingleLine(true);
        server.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        server.setText(Prefs.server(this));
        col.addView(server);

        col.addView(button("1. Guardar y empezar a escuchar", v -> {
            Prefs.save(this, server.getText().toString(), topic.getText().toString(), 10);
            ListenerService.restart(this);
            updateStatus();
        }));
        col.addView(button("2. Permitir mostrar sobre otras apps", v -> askOverlay()));
        col.addView(button("3. Probar el cartel", v ->
                Overlay.show(this, "Claude terminó ✅", "Así se va a ver el aviso en la tele.")));

        status = text("", 16, Color.WHITE);
        col.addView(status);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);

        if (!Prefs.topic(this).isEmpty()) ListenerService.start(this);
    }

    private void askOverlay() {
        if (Build.VERSION.SDK_INT < 23 || Overlay.canDraw(this)) { updateStatus(); return; }
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
            } catch (ActivityNotFoundException e2) {
                status.setText("Esta tele no tiene la pantalla del permiso. Mirá el README "
                        + "(sección \"Si no aparece el permiso\").");
            }
        }
    }

    private void updateStatus() {
        String overlay = Overlay.canDraw(this)
                ? "✔ Puede mostrarse sobre otras apps"
                : "✘ Falta el permiso para mostrarse sobre otras apps (botón 2)";
        status.setText("Estado: " + ListenerService.status + "\n" + overlay);
    }

    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { ui.removeCallbacks(refresh); super.onPause(); }
}
