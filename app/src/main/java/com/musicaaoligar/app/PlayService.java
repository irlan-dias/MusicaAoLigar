package com.musicaaoligar.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.view.KeyEvent;

/** Espera o Spotify abrir e envia "play" até a música começar (no máximo ~20 s). Depois se encerra. */
public class PlayService extends Service {
    private static final String CHANNEL = "bot_spotify";
    private volatile boolean running = false;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, notification());
        if (!running) {
            running = true;
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        SystemClock.sleep(4000);
                        for (int i = 0; i < 5; i++) {
                            if (isPlaying()) break;
                            play();
                            SystemClock.sleep(3000);
                        }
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

    private boolean isPlaying() {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.isMusicActive();
    }

    /** Tecla "play" pelo sistema e direto para o Spotify. */
    private void play() {
        long now = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0);
        KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0);
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.dispatchMediaKeyEvent(down);
                am.dispatchMediaKeyEvent(up);
            }
        } catch (Exception ignored) { }
        try {
            sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(BotActivity.SPOTIFY)
                    .putExtra(Intent.EXTRA_KEY_EVENT, down));
            sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(BotActivity.SPOTIFY)
                    .putExtra(Intent.EXTRA_KEY_EVENT, up));
        } catch (Exception ignored) { }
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
                .setContentText("Dando play no Spotify...")
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
