package ar.claude.tv;

import android.content.Context;
import android.content.SharedPreferences;

/** Configuración guardada en la tele. */
final class Prefs {
    static final String DEFAULT_SERVER = "https://ntfy.sh";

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
    static String lastId(Context c) { return sp(c).getString("last_id", ""); }

    static void save(Context c, String server, String topic, int seconds) {
        sp(c).edit().putString("server", server).putString("topic", topic)
                .putInt("seconds", seconds).remove("last_id").apply();
    }
    static void setLastId(Context c, String id) { sp(c).edit().putString("last_id", id).apply(); }

    private Prefs() {}
}
