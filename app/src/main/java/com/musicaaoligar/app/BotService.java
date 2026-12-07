package com.musicaaoligar.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * O bot: liga o Wi-Fi, espera 10 s, abre o Spotify e dá play.
 * Também mantém a barra do rodapé com os controles de som.
 */
public class BotService extends Service {
    static final String ACTION_RUN = "run";
    static final String ACTION_STOP = "stop";
    private static final String CHANNEL = "bot_spotify";
    private static final int WIFI_WAIT_MS = 0;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private LinearLayout bar;
    private volatile boolean running = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, notification());
        String action = intent == null ? null : intent.getAction();

        if (ACTION_STOP.equals(action)) {
            removeBar();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        showBar();
        if (ACTION_RUN.equals(action) && !running) {
            running = true;
            new Thread(new Runnable() {
                @Override public void run() {
                    try { sequence(); } finally { running = false; }
                }
            }).start();
        }
        return START_STICKY;
    }

    /** A sequência do bot. */
    private void sequence() {
        // 1) Ligar o Wi-Fi
        try {
            WifiManager w = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (w != null && !w.isWifiEnabled()) w.setWifiEnabled(true);
        } catch (Exception ignored) { }
        toast("Wi-Fi ligado. Abrindo o Spotify...");

        // 2) Sem espera: abre o Spotify na hora
        if (WIFI_WAIT_MS > 0) SystemClock.sleep(WIFI_WAIT_MS);

        // 3) Abrir o Spotify
        Intent spotify = getPackageManager().getLaunchIntentForPackage(Media.SPOTIFY);
        if (spotify == null) {
            toast("Spotify não está instalado.");
            return;
        }
        spotify.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            startActivity(spotify);
        } catch (Exception e) {
            toast("Não consegui abrir o Spotify.");
            return;
        }

        // 4) Dar play (tenta algumas vezes até a música começar)
        SystemClock.sleep(5000);
        for (int i = 0; i < 4; i++) {
            if (Media.isPlaying(this)) return;
            Media.play(this);
            SystemClock.sleep(3000);
        }
    }

    // ------------------------------------------------------------------ barra

    @SuppressWarnings("deprecation")
    private void showBar() {
        if (bar != null) return;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(Color.argb(220, 20, 20, 20));
        bar.setPadding(dp(4), dp(2), dp(4), dp(2));

        addButton("⏮", new Runnable() { public void run() { Media.previous(BotService.this); } });
        addButton("▶", new Runnable() { public void run() { Media.play(BotService.this); } });
        addButton("⏸", new Runnable() { public void run() { Media.pause(BotService.this); } });
        addButton("⏭", new Runnable() { public void run() { Media.next(BotService.this); } });
        addButton("🔉", new Runnable() { public void run() { Media.volumeDown(BotService.this); } });
        addButton("🔇", new Runnable() { public void run() { Media.mute(BotService.this); } });
        addButton("🔊", new Runnable() { public void run() { Media.volumeUp(BotService.this); } });
        addButton("✕", new Runnable() { public void run() {
            startService(new Intent(BotService.this, BotService.class).setAction(ACTION_STOP));
        } });

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM;
        try {
            wm.addView(bar, p);
        } catch (Exception e) {
            bar = null;
            toast("Não consegui mostrar a barra. Verifique a permissão \"Sobrepor a outros apps\".");
        }
    }

    private void addButton(String label, final Runnable action) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(26);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(8));
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        bar.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void removeBar() {
        if (wm != null && bar != null) {
            try { wm.removeView(bar); } catch (Exception ignored) { }
        }
        bar = null;
    }

    // ------------------------------------------------------------------ apoio

    void toast(final String msg) {
        main.post(new Runnable() {
            @Override public void run() {
                Toast.makeText(BotService.this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @SuppressWarnings("deprecation")
    private Notification notification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(new NotificationChannel(
                        CHANNEL, "Bot Spotify", NotificationManager.IMPORTANCE_LOW));
            }
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Bot Spotify")
                .setContentText("Barra de controle ativa")
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        removeBar();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
