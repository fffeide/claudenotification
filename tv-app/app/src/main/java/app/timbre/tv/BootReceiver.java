package app.timbre.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Arranca a escuchar cuando se prende la tele o se actualiza la app. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Prefs.topic(c).isEmpty()) ListenerService.start(c);
    }
}
