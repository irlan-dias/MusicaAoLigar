package com.musicaaoligar.app;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;

/** Comandos de som: play, pausa, avançar, voltar, mudo e volume. */
public final class Media {
    static final String SPOTIFY = "com.spotify.music";
    private static boolean mutedLegacy = false;

    private Media() {}

    private static AudioManager am(Context c) {
        return (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
    }

    public static void play(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_PLAY, true); }
    public static void pause(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_PAUSE, false); }
    public static void next(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_NEXT, false); }
    public static void previous(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false); }

    public static boolean isPlaying(Context c) {
        AudioManager am = am(c);
        return am != null && am.isMusicActive();
    }

    public static void volumeUp(Context c) {
        AudioManager am = am(c);
        if (am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
    }

    public static void volumeDown(Context c) {
        AudioManager am = am(c);
        if (am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
    }

    @SuppressWarnings("deprecation")
    public static void toggleMute(Context c) {
        AudioManager am = am(c);
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= 23) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
        } else {
            mutedLegacy = !mutedLegacy;
            am.setStreamMute(AudioManager.STREAM_MUSIC, mutedLegacy);
        }
    }

    /**
     * Envia uma tecla de mídia pelo sistema. Para o play, também envia direto
     * ao Spotify, que é o que garante a música começar logo depois do boot.
     */
    private static void key(Context c, int code, boolean alsoSpotify) {
        long now = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0);
        KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0);
        try {
            AudioManager am = am(c);
            if (am != null) {
                am.dispatchMediaKeyEvent(down);
                am.dispatchMediaKeyEvent(up);
            }
        } catch (Throwable t) {
            DiagLog.error(c, "tecla de mídia", t);
        }
        if (alsoSpotify) {
            try {
                c.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY)
                        .putExtra(Intent.EXTRA_KEY_EVENT, down));
                c.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY)
                        .putExtra(Intent.EXTRA_KEY_EVENT, up));
            } catch (Exception ignored) { }
        }
    }
}
