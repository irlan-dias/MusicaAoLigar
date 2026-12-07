package com.musicaaoligar.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;

import java.util.List;

/**
 * Tela inicial "de passagem". Quando a central multimídia liga, o Android abre a
 * tela inicial; se esta for a escolhida, ela dispara a música (uma vez por partida
 * do carro) e logo em seguida abre a tela inicial original da central.
 */
public class HomeProxyActivity extends Activity {
    /** Zera sozinho quando a central fecha o app ao desligar o carro. */
    private static boolean triggeredThisSession = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DiagLog.installCrashHandler(this);
        if (!triggeredThisSession) {
            triggeredThisSession = true;
            DiagLog.add(this, "Tela inicial aberta: carro ligou");
            try {
                ControlBarService.start(this, true);
            } catch (Throwable t) {
                DiagLog.error(this, "serviço pela tela inicial", t);
            }
            ControlBarService.triggerFromWake(this, "tela inicial");
        }
        openRealLauncher();
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openRealLauncher();
        finish();
        overridePendingTransition(0, 0);
    }

    private void openRealLauncher() {
        ComponentName target = realLauncher(this);
        if (target == null) {
            DiagLog.add(this, "Nenhuma outra tela inicial encontrada");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .setComponent(target)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Throwable t) {
            DiagLog.error(this, "abrir tela inicial original", t);
        }
    }

    /** A tela inicial original da central: a primeira que não é este app. */
    static ComponentName realLauncher(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> list = pm.queryIntentActivities(home, 0);
        ComponentName fallback = null;
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
            // A tela de configurações de fallback do Android não serve como tela inicial.
            if (pkg.equals("com.android.settings")) { if (fallback == null) fallback = cn; continue; }
            return cn;
        }
        return fallback;
    }

    /** Se este app está escolhido como tela inicial padrão. */
    static boolean isDefaultHome(Context c) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo ri = c.getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return ri != null && ri.activityInfo != null && c.getPackageName().equals(ri.activityInfo.packageName);
    }
}
