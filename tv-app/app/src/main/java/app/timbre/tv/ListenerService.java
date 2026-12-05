package app.timbre.tv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Queda conectado a ntfy y muestra cada mensaje que llega. */
public class ListenerService extends Service {
    private static final String TAG = "Timbre";
    private static final String CHANNEL = "listener";
    /** Al reconectar, no mostrar avisos más viejos que esto. */
    private static final long MAX_AGE_SECONDS = 10 * 60;

    static volatile String status = "Detenido";
    static volatile boolean connected;

    /** La pantalla de la app escucha esto para reaccionar a un aviso real. */
    interface OnMessage { void onMessage(String title, String message); }
    static volatile OnMessage onMessage;

    private volatile boolean running;
    private Thread worker;

    static void start(Context c) {
        Intent i = new Intent(c, ListenerService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void restart(Context c) {
        c.stopService(new Intent(c, ListenerService.class));
        start(c);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (worker == null || !worker.isAlive()) {
            running = true;
            worker = new Thread(this::loop, "ntfy");
            worker.start();
        }
        return START_STICKY;
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "Escuchando avisos", NotificationManager.IMPORTANCE_MIN));
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Notification n = b.setContentTitle("Timbre")
                .setContentText("Escuchando avisos")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    private void loop() {
        long backoff = 2000;
        while (running) {
            String topic = Prefs.topic(this);
            if (topic.isEmpty()) {
                status = "Falta el tema";
                connected = false;
                sleep(5000);
                continue;
            }
            HttpURLConnection conn = null;
            try {
                String url = Prefs.server(this) + "/" + URLEncoder.encode(topic, "UTF-8") + "/json";
                String last = Prefs.lastId(this);
                if (!last.isEmpty()) url += "?since=" + URLEncoder.encode(last, "UTF-8");
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(120000); // ntfy manda un keepalive cada ~45 s
                conn.setRequestProperty("User-Agent", "Timbre");
                String token = Prefs.token(this);
                if (!token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
                int code = conn.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                status = "Conectado";
                connected = true;
                backoff = 2000;
                BufferedReader r = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while (running && (line = r.readLine()) != null) handle(line);
            } catch (Exception e) {
                Log.w(TAG, "Conexión cortada: " + e);
                status = "Reconectando…";
                connected = false;
            } finally {
                if (conn != null) conn.disconnect();
            }
            if (running) {
                sleep(backoff);
                backoff = Math.min(backoff * 2, 60000);
            }
        }
    }

    private void handle(String line) {
        try {
            JSONObject o = new JSONObject(line);
            if (!"message".equals(o.optString("event"))) return;
            Prefs.setLastId(this, o.optString("id"));
            long age = System.currentTimeMillis() / 1000 - o.optLong("time", 0);
            if (age > MAX_AGE_SECONDS) return;
            String message = o.optString("message", "");
            String title = o.optString("title", "");
            if (title.isEmpty()) { title = message; message = ""; }
            Prefs.addHistory(this, title, message, o.optLong("time"));
            Overlay.show(this, title, message);
            OnMessage l = onMessage;
            if (l != null) {
                final String t = title, m = message;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> l.onMessage(t, m));
            }
        } catch (Exception e) {
            Log.w(TAG, "Mensaje inválido: " + e);
        }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }

    @Override
    public void onDestroy() {
        running = false;
        if (worker != null) worker.interrupt();
        status = "Detenido";
        connected = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
