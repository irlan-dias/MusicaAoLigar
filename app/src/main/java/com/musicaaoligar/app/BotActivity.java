package com.musicaaoligar.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/** Ícone "Bot Spotify": inicia o bot e fecha na hora, sem mostrar tela. */
public class BotActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // A barra do rodapé e a abertura do Spotify precisam desta permissão (só na 1ª vez)
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Ative \"Sobrepor a outros apps\" para o Bot Spotify e toque no ícone de novo",
                    Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
            finish();
            return;
        }

        Intent run = new Intent(this, BotService.class).setAction(BotService.ACTION_RUN);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(run); else startService(run);
        if (GestureService.instance == null && !Prefs.accHintShown(this)) {
            Prefs.setAccHintShown(this);
            Toast.makeText(this, "Dica: para o volume da barra funcionar, abra \"Bot Spotify - Ajustes\"",
                    Toast.LENGTH_LONG).show();
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
