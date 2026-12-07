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
    public static void pause(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_PAUSE, true); }
    public static void next(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_NEXT, false); }
    public static void previous(Context c) { key(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS, false); }

    public static boolean isPlaying(Context c) {
        AudioManager am = am(c);
        return am != null && am.isMusicActive();
    }

    private static int savedVolume = -1;

    public static int volume(Context c) {
        AudioManager am = am(c);
        return am == null ? -1 : am.getStreamVolume(AudioManager.STREAM_MUSIC);
    }

    public static int maxVolume(Context c) {
        AudioManager am = am(c);
        return am == null ? -1 : am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    }

    public static void volumeUp(Context c) { changeVolume(c, true); }
    public static void volumeDown(Context c) { changeVolume(c, false); }

    /** Tenta um método; se o volume não mudar, tenta o próximo. Tudo vai para o registro. */
    private static void changeVolume(Context c, boolean up) {
        AudioManager am = am(c);
        if (am == null) { DiagLog.add(c, "Volume: AudioManager indisponível"); return; }
        int dir = up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        int before = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        String label = up ? "Volume +" : "Volume −";
        if ((up && before >= max) || (!up && before <= 0)) {
            DiagLog.add(c, label + ": já está no " + (up ? "máximo" : "mínimo") + " (" + before + "/" + max + ")");
            return;
        }
        // Método A: volume de música
        try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI); }
        catch (Throwable t) { DiagLog.error(c, "volume A", t); }
        int after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método A)"); return; }
        // Método B: volume sugerido pelo sistema
        try { am.adjustSuggestedStreamVolume(dir, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI); }
        catch (Throwable t) { DiagLog.error(c, "volume B", t); }
        after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método B)"); return; }
        // Método C: tecla de volume
        int code = up ? KeyEvent.KEYCODE_VOLUME_UP : KeyEvent.KEYCODE_VOLUME_DOWN;
        try {
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        } catch (Throwable t) { DiagLog.error(c, "volume C", t); }
        after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método C)"); return; }
        // Método D: definir o valor direto
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, before + (up ? 1 : -1))),
                    AudioManager.FLAG_SHOW_UI);
        } catch (Throwable t) { DiagLog.error(c, "volume D", t); }
        after = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        DiagLog.add(c, label + ": " + before + " → " + after + "/" + max
                + (after != before ? " (método D)" : " — nenhum método mudou o volume"));
    }

    @SuppressWarnings("deprecation")
    public static void toggleMute(Context c) {
        AudioManager am = am(c);
        if (am == null) return;
        int before = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        boolean mutedBefore = isMuted(c);
        if (mutedBefore) {
            // Tirar do mudo
            try {
                if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                else am.setStreamMute(AudioManager.STREAM_MUSIC, false);
            } catch (Throwable t) { DiagLog.error(c, "tirar mudo", t); }
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 && savedVolume > 0) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, savedVolume, AudioManager.FLAG_SHOW_UI);
            }
            mutedLegacy = false;
        } else {
            savedVolume = before;
            try {
                if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
                else am.setStreamMute(AudioManager.STREAM_MUSIC, true);
            } catch (Throwable t) { DiagLog.error(c, "mudo", t); }
            if (!isMuted(c)) {
                // Plano B: volume zero (o valor anterior fica guardado para voltar)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI);
            }
            mutedLegacy = true;
        }
        DiagLog.add(c, "Mudo: " + (mutedBefore ? "desligado" : "ligado") + " (volume " + before + " → "
                + am.getStreamVolume(AudioManager.STREAM_MUSIC) + ", mudo=" + isMuted(c) + ")");
    }

    public static boolean isMuted(Context c) {
        AudioManager am = am(c);
        if (am == null) return false;
        if (Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_MUSIC)) return true;
        return mutedLegacy && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0;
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
