package com.musicaaoligar.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

/**
 * Sequência depois que o tablet liga:
 * 1) espera 30 s, 2) liga o Wi-Fi, 3) espera 10 s (e a internet conectar),
 * 4) abre o Spotify na frente de tudo, 5) dá play.
 */
public class StartupService extends Service {
    static final String EXTRA_SKIP_BOOT_DELAY = "skipBootDelay";
    private static final String CHANNEL = "musica_ao_ligar";
    private static final int NOTIF_ID = 1;

    private volatile boolean running = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIF_ID, notification(this, CHANNEL, "Preparando a música..."));
        final boolean skipBootDelay = intent != null && intent.getBooleanExtra(EXTRA_SKIP_BOOT_DELAY, false);
        if (!running) {
            running = true;
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        doWork(skipBootDelay);
                    } finally {
                        running = false;
                        stopForeground(true);
                        stopSelf();
                    }
                }
            }).start();
        }
        return START_NOT_STICKY;
    }

    private void doWork(boolean skipBootDelay) {
        Context ctx = getApplicationContext();

        // 1) Esperar depois de ligar o tablet
        if (!skipBootDelay) {
            update("Aguardando o tablet terminar de ligar...");
            SystemClock.sleep(Prefs.bootDelay(ctx) * 1000L);
        }

        // 2) Ligar o Wi-Fi
        update("Ligando o Wi-Fi...");
        try {
            WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
            if (wm != null && !wm.isWifiEnabled()) wm.setWifiEnabled(true);
        } catch (Exception ignored) { }

        // 3) Esperar 10 s depois de ligar o Wi-Fi e seguir, conectado ou não
        update("Aguardando...");
        SystemClock.sleep(Prefs.wifiDelay(ctx) * 1000L);

        // 4) Abrir o Spotify por cima do que estiver na tela
        update("Abrindo o Spotify...");
        if (!openSpotify(ctx)) {
            update("Spotify não encontrado neste tablet.");
            SystemClock.sleep(5000);
            return;
        }

        // 5) Dar play (tenta algumas vezes até a música começar)
        update("Dando play...");
        for (int i = 0; i < 5; i++) {
            SystemClock.sleep(i == 0 ? 6000 : 4000);
            if (Media.isPlaying(ctx)) break;
            Media.play(ctx);
        }
    }

    private static boolean isOnline(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Exception e) {
            return false;
        }
    }

    static boolean openSpotify(Context ctx) {
        int flags = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT;
        String link = Prefs.playlist(ctx);
        if (link.length() > 0) {
            try {
                Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
                view.setPackage(Media.SPOTIFY);
                view.addFlags(flags);
                ctx.startActivity(view);
                return true;
            } catch (Exception ignored) { }
        }
        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(Media.SPOTIFY);
        if (launch == null) return false;
        launch.addFlags(flags);
        try {
            ctx.startActivity(launch);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void update(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, notification(this, CHANNEL, text));
    }

    @SuppressWarnings("deprecation")
    static Notification notification(Service s, String channel, String text) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) s.getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(channel) == null) {
                nm.createNotificationChannel(new NotificationChannel(
                        channel, "Música ao Ligar", NotificationManager.IMPORTANCE_LOW));
            }
            b = new Notification.Builder(s, channel);
        } else {
            b = new Notification.Builder(s);
        }
        return b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Música ao Ligar")
                .setContentText(text)
                .setOngoing(true)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
