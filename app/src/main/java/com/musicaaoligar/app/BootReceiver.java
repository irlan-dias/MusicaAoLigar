package com.musicaaoligar.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Recebe o aviso de que o tablet ligou: mostra a barra e inicia a sequência da música. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        DiagLog.add(context, "Tablet ligou (" + intent.getAction() + ")");
        try {
            if (Prefs.showBar(context)) ControlBarService.start(context);
        } catch (Throwable t) {
            DiagLog.error(context, "iniciar barra no boot", t);
        }
        if (!Prefs.isEnabled(context)) {
            DiagLog.add(context, "Música ao ligar está desativada");
            return;
        }
        try {
            Intent service = new Intent(context, StartupService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
        } catch (Throwable t) {
            DiagLog.error(context, "iniciar serviço no boot", t);
        }
    }
}
