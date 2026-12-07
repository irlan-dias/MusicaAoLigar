package com.musicaaoligar.app;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.Toast;

/** Comandos de música (direto ao Spotify) e de volume (pela barra lateral da central). */
public final class Media {
    static final String SPOTIFY = "com.spotify.music";
    private static final int MUTE_STEPS = 30;   // volume − até zerar
    private static final int UNMUTE_STEPS = 10; // volume + ao tirar do mudo

    private Media() {}

    // ------------------------------------------------------------- música

    public static void play(Context c)     { key(c, KeyEvent.KEYCODE_MEDIA_PLAY, true); }
    public static void pause(Context c)    { key(c, KeyEvent.KEYCODE_MEDIA_PAUSE, true); }
    public static void next(Context c)     { key(c, KeyEvent.KEYCODE_MEDIA_NEXT, false); }
    public static void previous(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false); }

    public static boolean isPlaying(Context c) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return am != null && am.isMusicActive();
    }

    private static void key(Context c, int code, boolean alsoSpotify) {
        long now = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0);
        KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0);
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.dispatchMediaKeyEvent(down);
                am.dispatchMediaKeyEvent(up);
            }
        } catch (Exception ignored) { }
        if (alsoSpotify) {
            try {
                c.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY)
                        .putExtra(Intent.EXTRA_KEY_EVENT, down));
                c.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY)
                        .putExtra(Intent.EXTRA_KEY_EVENT, up));
            } catch (Exception ignored) { }
        }
    }

    // ------------------------------------------------------------- volume

    public static void volumeUp(Context c)   { Prefs.setMuted(c, false); press(c, true, 1); }
    public static void volumeDown(Context c) { press(c, false, 1); }

    /** Mudo = volume − até zerar; tocar de novo sobe alguns níveis. */
    public static void mute(Context c) {
        if (Prefs.muted(c)) {
            Prefs.setMuted(c, false);
            press(c, true, UNMUTE_STEPS);
        } else {
            Prefs.setMuted(c, true);
            press(c, false, MUTE_STEPS);
        }
    }

    private static void press(final Context c, boolean up, int times) {
        GestureService g = GestureService.instance;
        if (g == null) {
            new Handler(Looper.getMainLooper()).post(new Runnable() {
                @Override public void run() {
                    Toast.makeText(c, "Para o volume funcionar, ative o \"Bot Spotify\" em Configurações → Acessibilidade "
                            + "(veja o ícone Bot Spotify - Ajustes).", Toast.LENGTH_LONG).show();
                }
            });
            return;
        }
        g.pressVolume(up, times);
    }
}
