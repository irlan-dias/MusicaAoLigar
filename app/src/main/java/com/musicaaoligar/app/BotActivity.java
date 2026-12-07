package com.musicaaoligar.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/**
 * O bot: liga o Wi-Fi, abre o Spotify na hora e pede o play.
 * Não mostra nenhuma tela: abre, executa e fecha.
 */
public class BotActivity extends Activity {
    static final String SPOTIFY = "com.spotify.music";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        run(this);
        finish();
        overridePendingTransition(0, 0);
    }

    static void run(Context c) {
        // 1) Ligar o Wi-Fi
        try {
            WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (w != null && !w.isWifiEnabled()) w.setWifiEnabled(true);
        } catch (Exception ignored) { }

        // 2) Abrir o Spotify na hora
        Intent spotify = c.getPackageManager().getLaunchIntentForPackage(SPOTIFY);
        if (spotify == null) {
            Toast.makeText(c, "Spotify não está instalado.", Toast.LENGTH_LONG).show();
            return;
        }
        spotify.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            c.startActivity(spotify);
        } catch (Exception e) {
            Toast.makeText(c, "Não consegui abrir o Spotify.", Toast.LENGTH_LONG).show();
            return;
        }

        // 3) Dar play (o serviço espera o Spotify carregar)
        try {
            Intent play = new Intent(c, PlayService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(play); else c.startService(play);
        } catch (Exception ignored) { }
    }
}
