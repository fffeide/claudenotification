package app.timbre.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/** Configuración e historial guardados en la tele. */
final class Prefs {
    static final String DEFAULT_SERVER = "https://ntfy.sh";
    static final int[] DURATIONS = {6, 10, 15, 25};
    static final String[] SIZES = {"Chico", "Mediano", "Grande"};
    static final float[] SIZE_SCALE = {0.62f, 0.8f, 1f};
    static final String[] POSITIONS = {"Arriba a la derecha", "Arriba a la izquierda", "Abajo a la derecha"};

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("claude_tv", Context.MODE_PRIVATE);
    }

    static String topic(Context c) { return sp(c).getString("topic", "").trim(); }
    static String server(Context c) {
        String s = sp(c).getString("server", DEFAULT_SERVER).trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s.isEmpty() ? DEFAULT_SERVER : s;
    }
    static int seconds(Context c) { return sp(c).getInt("seconds", 10); }
    static int position(Context c) { return sp(c).getInt("position", 0); }
    static int size(Context c) { return sp(c).getInt("size", 0); }
    static float scale(Context c) { return SIZE_SCALE[Math.min(size(c), SIZE_SCALE.length - 1)]; }
    static void setSize(Context c, int v) { sp(c).edit().putInt("size", v).apply(); }
    static boolean sound(Context c) { return sp(c).getBoolean("sound", true); }
    static boolean onboarded(Context c) { return sp(c).getBoolean("onboarded", false); }
    static String token(Context c) { return sp(c).getString("token", "").trim(); }
    static String lastId(Context c) { return sp(c).getString("last_id", ""); }

    static void setTopic(Context c, String topic) {
        sp(c).edit().putString("topic", topic.trim()).remove("last_id").apply();
    }
    static void setServer(Context c, String v) { sp(c).edit().putString("server", v.trim()).remove("last_id").apply(); }
    static void setToken(Context c, String v) { sp(c).edit().putString("token", v.trim()).apply(); }

    /**
     * Tema privado al azar (16 caracteres, ~80 bits). Funciona como una contraseña:
     * quien lo sepa puede leer y mandar avisos, así que nunca se publica.
     */
    static String newTopic() {
        String abc = "abcdefghijkmnpqrstuvwxyz23456789"; // sin letras que se confunden
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder b = new StringBuilder("timbre-");
        for (int i = 0; i < 16; i++) b.append(abc.charAt(r.nextInt(abc.length())));
        return b.toString();
    }

    /** La primera vez, la tele se inventa su propio tema. */
    static String ensureTopic(Context c) {
        String t = topic(c);
        if (t.isEmpty()) { t = newTopic(); setTopic(c, t); }
        return t;
    }

    static void setSeconds(Context c, int s) { sp(c).edit().putInt("seconds", s).apply(); }
    static void setPosition(Context c, int p) { sp(c).edit().putInt("position", p).apply(); }
    static void setSound(Context c, boolean on) { sp(c).edit().putBoolean("sound", on).apply(); }
    static void setOnboarded(Context c, boolean on) { sp(c).edit().putBoolean("onboarded", on).apply(); }
    static void setLastId(Context c, String id) { sp(c).edit().putString("last_id", id).apply(); }

    /** Guarda los últimos 20 avisos (el más nuevo primero). */
    static synchronized void addHistory(Context c, String title, String message, long time) {
        try {
            JSONArray old = history(c), out = new JSONArray();
            out.put(new JSONObject().put("t", title).put("m", message).put("time", time));
            for (int i = 0; i < old.length() && out.length() < 20; i++) out.put(old.get(i));
            sp(c).edit().putString("history", out.toString()).apply();
        } catch (Exception ignored) {}
    }

    static JSONArray history(Context c) {
        try { return new JSONArray(sp(c).getString("history", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    private Prefs() {}
}
