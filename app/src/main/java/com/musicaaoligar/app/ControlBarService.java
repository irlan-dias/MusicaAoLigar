package com.musicaaoligar.app;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Barra fixa no rodapé da tela, por cima de qualquer app:
 * ⏮ voltar · ▶ play · ⏸ pausa · ⏭ avançar · 🔇 mudo · 🔉 volume − · 🔊 volume +
 * O botão ▾ recolhe a barra num botãozinho no canto; tocando nele, ela volta.
 */
public class ControlBarService extends Service {
    private static final String CHANNEL = "barra_controle";
    private static final int NOTIF_ID = 2;

    private WindowManager wm;
    private LinearLayout bar;
    private LinearLayout controls;
    private TextView toggle;
    private TextView volLabel;
    private WindowManager.LayoutParams params;
    private boolean collapsed = false;
    private BroadcastReceiver wakeReceiver;
    private static long lastTrigger = 0;

    /** Ações que centrais multimídia enviam quando o carro liga (ACC) ou a tela acorda. */
    static final String[] WAKE_ACTIONS = {
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_USER_PRESENT,
            "android.intent.action.ACC_ON",
            "com.fyt.boot.ACCON",
            "com.glsx.boot.ACCON",
            "com.ts.main.ACC_ON",
            "com.microntek.acc.on",
            "com.syu.ms.acc_on",
            "com.unisoc.acc.on",
            "android.intent.action.ACTION_ACC_ON",
            "com.tw.acc.on",
            "com.android.server.ACC_ON",
            "autochips.intent.action.QB_POWERON",
            "android.intent.action.FAST_BOOT_COMPLETED"
    };

    /** Inicia a sequência da música, no máximo uma vez a cada 2 minutos. */
    static void triggerFromWake(Context c, String why) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastTrigger < 120_000) return;
        lastTrigger = now;
        DiagLog.add(c, "Central acordou (" + why + ")");
        if (!Prefs.isEnabled(c)) return;
        try {
            Intent s = new Intent(c, StartupService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
        } catch (Throwable t) {
            DiagLog.error(c, "iniciar ao acordar", t);
        }
    }

    private void registerWake() {
        if (wakeReceiver != null) return;
        wakeReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                triggerFromWake(c, i.getAction());
            }
        };
        IntentFilter f = new IntentFilter();
        for (String a : WAKE_ACTIONS) f.addAction(a);
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(wakeReceiver, f, Context.RECEIVER_EXPORTED);
            else registerReceiver(wakeReceiver, f);
            DiagLog.add(this, "Aguardando a central acordar (tela/ACC)");
        } catch (Throwable t) {
            DiagLog.error(this, "registrar acordar", t);
        }
    }

    static final String EXTRA_FROM_APP = "fromApp";

    public static void start(Context c) { start(c, false); }

    public static void start(Context c, boolean fromApp) {
        Intent i = new Intent(c, ControlBarService.class).putExtra(EXTRA_FROM_APP, fromApp);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, ControlBarService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        DiagLog.installCrashHandler(this);
        try {
            startForeground(NOTIF_ID, StartupService.notification(this, CHANNEL, "Barra de controle do som ativa"));
        } catch (Throwable t) {
            DiagLog.error(this, "barra startForeground", t);
        }
        boolean firstStart = wakeReceiver == null;
        registerWake();
        // A central fecha o app ao desligar o carro. Quando ela acorda, o Android
        // reabre este serviço sozinho (intent nulo): isso significa "carro ligou".
        if (intent == null) {
            triggerFromWake(this, "app reaberto pelo sistema ao acordar");
        } else if (firstStart && !intent.getBooleanExtra(EXTRA_FROM_APP, false)) {
            triggerFromWake(this, "serviço iniciado sem abrir o app");
        }
        if (!Prefs.showBar(this)) return START_STICKY;
        if (bar == null) {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                DiagLog.add(this, "Barra: sem permissão de abrir sobre outros apps");
                return START_STICKY;
            }
            try {
                showBar();
                DiagLog.add(this, "Barra de controle exibida ✅");
            } catch (Throwable t) {
                DiagLog.error(this, "mostrar barra", t);
                bar = null;
            }
        }
        return START_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void showBar() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(Color.argb(210, 20, 20, 20));
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));

        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.addView(btn("⏮", new View.OnClickListener() { public void onClick(View v) { Media.previous(ControlBarService.this); } }));
        controls.addView(btn("▶", new View.OnClickListener() { public void onClick(View v) { Media.play(ControlBarService.this); } }));
        controls.addView(btn("⏸", new View.OnClickListener() { public void onClick(View v) { Media.pause(ControlBarService.this); } }));
        controls.addView(btn("⏭", new View.OnClickListener() { public void onClick(View v) { Media.next(ControlBarService.this); } }));
        controls.addView(btn("🔇", new View.OnClickListener() { public void onClick(View v) { Media.toggleMute(ControlBarService.this); refreshVolume(); } }));
        controls.addView(btn("🔉", new View.OnClickListener() { public void onClick(View v) { Media.volumeDown(ControlBarService.this); refreshVolume(); } }));
        volLabel = new TextView(this);
        volLabel.setTextColor(Color.WHITE);
        volLabel.setTextSize(18);
        volLabel.setGravity(Gravity.CENTER);
        volLabel.setMinWidth(dp(56));
        controls.addView(volLabel);
        controls.addView(btn("🔊", new View.OnClickListener() { public void onClick(View v) { Media.volumeUp(ControlBarService.this); refreshVolume(); } }));
        bar.addView(controls, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        toggle = btn("▾", new View.OnClickListener() { public void onClick(View v) { setCollapsed(!collapsed); } });
        bar.addView(toggle);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM | Gravity.END;
        wm.addView(bar, params);
        refreshVolume();
    }

    private void refreshVolume() {
        if (volLabel == null) return;
        volLabel.setText(Media.isMuted(this) ? "mudo" : (Media.volume(this) + "/" + Media.maxVolume(this)));
        // Atualiza de novo logo depois, caso o sistema aplique a mudança com atraso
        volLabel.postDelayed(new Runnable() {
            @Override public void run() {
                if (volLabel != null) volLabel.setText(Media.isMuted(ControlBarService.this)
                        ? "mudo" : (Media.volume(ControlBarService.this) + "/" + Media.maxVolume(ControlBarService.this)));
            }
        }, 600);
    }

    private void setCollapsed(boolean c) {
        collapsed = c;
        controls.setVisibility(c ? View.GONE : View.VISIBLE);
        toggle.setText(c ? "🎵" : "▾");
        params.width = c ? WindowManager.LayoutParams.WRAP_CONTENT : WindowManager.LayoutParams.MATCH_PARENT;
        bar.setBackgroundColor(c ? Color.argb(160, 20, 20, 20) : Color.argb(210, 20, 20, 20));
        wm.updateViewLayout(bar, params);
        refreshVolume();
    }

    private TextView btn(String label, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(26);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(6), dp(14), dp(6));
        t.setClickable(true);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), 0, dp(4), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        if (wakeReceiver != null) {
            try { unregisterReceiver(wakeReceiver); } catch (Exception ignored) { }
            wakeReceiver = null;
        }
        if (wm != null && bar != null) {
            try { wm.removeView(bar); } catch (Exception ignored) { }
        }
        bar = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
