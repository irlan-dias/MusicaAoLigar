package com.musicaaoligar.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Recebe o aviso de que o aparelho ligou (boot) ou de que a central multimídia
 * acordou (ACC). Liga o serviço permanente e inicia a sequência da música.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction() == null ? "" : intent.getAction();
        DiagLog.add(context, "Aviso recebido: " + action);
        try {
            ControlBarService.start(context);
        } catch (Throwable t) {
            DiagLog.error(context, "iniciar serviço permanente", t);
        }
        ControlBarService.triggerFromWake(context, action);
    }
}
