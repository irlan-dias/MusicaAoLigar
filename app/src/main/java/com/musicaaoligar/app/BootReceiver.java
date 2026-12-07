package com.musicaaoligar.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Se a central avisar que ligou, abre o bot (que liga o Wi-Fi, abre o Spotify e dá play). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            context.startActivity(new Intent(context, BotActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }
}
