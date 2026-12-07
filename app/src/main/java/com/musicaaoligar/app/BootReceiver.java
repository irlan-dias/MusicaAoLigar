package com.musicaaoligar.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Recebe o aviso de que o tablet ligou: mostra a barra e inicia a sequência da música. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Prefs.showBar(context)) ControlBarService.start(context);
        if (!Prefs.isEnabled(context)) return;
        Intent service = new Intent(context, StartupService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(service);
        } else {
            context.startService(service);
        }
    }
}
