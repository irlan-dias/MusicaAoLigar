package com.musicaaoligar.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** Ícone "Tocar Spotify": faz o mesmo que o botão Testar agora e fecha na hora. */
public class QuickPlayActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DiagLog.installCrashHandler(this);
        DiagLog.add(this, "--- Ícone Tocar Spotify ---");
        try {
            ControlBarService.start(this, true);
            Intent s = new Intent(this, StartupService.class)
                    .putExtra(StartupService.EXTRA_SKIP_BOOT_DELAY, true);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(s); else startService(s);
            Toast.makeText(this, "Abrindo o Spotify em alguns segundos...", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            DiagLog.error(this, "ícone Tocar Spotify", t);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
