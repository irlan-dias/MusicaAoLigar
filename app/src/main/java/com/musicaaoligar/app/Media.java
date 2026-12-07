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

    /** Canal usado pela barra: o descoberto no diagnóstico, ou o de música. */
    static int stream(Context c) {
        int s = Prefs.volStream(c);
        return s >= 0 ? s : AudioManager.STREAM_MUSIC;
    }

    public static int volume(Context c) {
        AudioManager am = am(c);
        try { return am == null ? -1 : am.getStreamVolume(stream(c)); } catch (Throwable t) { return -1; }
    }

    public static int maxVolume(Context c) {
        AudioManager am = am(c);
        try { return am == null ? -1 : am.getStreamMaxVolume(stream(c)); } catch (Throwable t) { return -1; }
    }

    // ---------- Acesso root (simula o botão físico de volume) ----------
    private static Boolean rootChecked = null;

    static boolean hasSuBinary() {
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
                "/system/sbin/su", "/vendor/bin/su", "/data/local/xbin/su", "/data/local/bin/su"};
        for (String p : paths) if (new java.io.File(p).exists()) return true;
        return false;
    }

    /** Executa um comando como root. Retorna true se terminou com sucesso. */
    static boolean runRoot(String cmd) {
        if (!hasSuBinary()) return false;
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            boolean ok;
            if (Build.VERSION.SDK_INT >= 26) {
                ok = p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0;
            } else {
                ok = p.waitFor() == 0;
            }
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Simula a tecla física (24 = volume +, 25 = volume −, 164 = mudo) via root, em segundo plano. */
    static void rootKey(final Context c, final int keycode, final String label) {
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = runRoot("input keyevent " + keycode);
                if (rootChecked == null || rootChecked != ok) {
                    rootChecked = ok;
                }
                DiagLog.add(c, label + " via root (tecla física): " + (ok ? "OK" : "sem root / negado"));
            }
        }).start();
    }

    /** Liga a gravação de todos os canais de volume por 20 s, para descobrir qual o volante mexe. */
    public static void diagnoseVolume(final Context c) {
        new Thread(new Runnable() {
            @Override public void run() {
                AudioManager am = am(c);
                if (am == null) return;
                final int N = 12;
                int[] last = new int[N];
                int[] changes = new int[N];
                StringBuilder sb = new StringBuilder("Volumes iniciais:");
                for (int i = 0; i < N; i++) {
                    try { last[i] = am.getStreamVolume(i); } catch (Throwable t) { last[i] = -999; }
                    if (last[i] != -999) {
                        int max = -1;
                        try { max = am.getStreamMaxVolume(i); } catch (Throwable ignored) { }
                        sb.append(" [").append(i).append("]=").append(last[i]).append("/").append(max);
                    }
                }
                DiagLog.add(c, "=== DIAGNÓSTICO DE VOLUME: aperte o volume no VOLANTE agora (20 s) ===");
                DiagLog.add(c, sb.toString());
                DiagLog.add(c, "Root (su) encontrado: " + (hasSuBinary() ? "SIM" : "NÃO"));
                long end = SystemClock.elapsedRealtime() + 20_000;
                while (SystemClock.elapsedRealtime() < end) {
                    SystemClock.sleep(400);
                    for (int i = 0; i < N; i++) {
                        if (last[i] == -999) continue;
                        int v;
                        try { v = am.getStreamVolume(i); } catch (Throwable t) { continue; }
                        if (v != last[i]) {
                            DiagLog.add(c, "Canal [" + i + "] mudou: " + last[i] + " → " + v);
                            last[i] = v;
                            changes[i]++;
                        }
                    }
                }
                int best = -1;
                for (int i = 0; i < N; i++) if (changes[i] > 0 && (best < 0 || changes[i] > changes[best])) best = i;
                if (best >= 0) {
                    Prefs.setVolStream(c, best);
                    DiagLog.add(c, "=== FIM: o volante mexe no canal [" + best + "]. A barra vai usar esse canal. ===");
                } else {
                    DiagLog.add(c, "=== FIM: nenhum canal do Android mudou com o volante (volume é do chip da central) ===");
                }
            }
        }).start();
    }

    public static void volumeUp(Context c) { changeVolume(c, true); }
    public static void volumeDown(Context c) { changeVolume(c, false); }

    /** Tenta um método; se o volume não mudar, tenta o próximo. Tudo vai para o registro. */
    /** Se a central tiver root, usa a tecla física (mesmo caminho do volante); senão, os métodos do Android. */
    private static void changeVolume(final Context c, final boolean up) {
        new Thread(new Runnable() {
            @Override public void run() {
                String label = up ? "Volume +" : "Volume −";
                if (hasSuBinary() && runRoot("input keyevent " + (up ? 24 : 25))) {
                    DiagLog.add(c, label + " via root (tecla física): OK");
                    return;
                }
                androidVolume(c, up);
            }
        }).start();
    }

    private static void androidVolume(Context c, boolean up) {
        AudioManager am = am(c);
        if (am == null) { DiagLog.add(c, "Volume: AudioManager indisponível"); return; }
        int st = stream(c);
        int dir = up ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        int before = am.getStreamVolume(st);
        int max = am.getStreamMaxVolume(st);
        String label = up ? "Volume +" : "Volume −";
        if ((up && before >= max) || (!up && before <= 0)) {
            DiagLog.add(c, label + ": Android já no " + (up ? "máximo" : "mínimo") + " (" + before + "/" + max + ")");
            return;
        }
        // Método A: volume de música
        try { am.adjustStreamVolume(st, dir, AudioManager.FLAG_SHOW_UI); }
        catch (Throwable t) { DiagLog.error(c, "volume A", t); }
        int after = am.getStreamVolume(st);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método A)"); return; }
        // Método B: volume sugerido pelo sistema
        try { am.adjustSuggestedStreamVolume(dir, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI); }
        catch (Throwable t) { DiagLog.error(c, "volume B", t); }
        after = am.getStreamVolume(st);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método B)"); return; }
        // Método C: tecla de volume
        int code = up ? KeyEvent.KEYCODE_VOLUME_UP : KeyEvent.KEYCODE_VOLUME_DOWN;
        try {
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        } catch (Throwable t) { DiagLog.error(c, "volume C", t); }
        after = am.getStreamVolume(st);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método C)"); return; }
        // Método D: definir o valor direto
        try {
            am.setStreamVolume(st, Math.max(0, Math.min(max, before + (up ? 1 : -1))),
                    AudioManager.FLAG_SHOW_UI);
        } catch (Throwable t) { DiagLog.error(c, "volume D", t); }
        after = am.getStreamVolume(st);
        if (after != before) { DiagLog.add(c, label + ": " + before + " → " + after + "/" + max + " (método D)"); return; }
        DiagLog.add(c, label + ": nenhum método mudou o volume do Android (canal " + st + ")");
    }

    @SuppressWarnings("deprecation")
    public static void toggleMute(Context c) {
        AudioManager am = am(c);
        if (am == null) return;
        int st = stream(c);
        int before = am.getStreamVolume(st);
        boolean mutedBefore = isMuted(c);
        if (mutedBefore) {
            // Tirar do mudo
            try {
                if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(st, AudioManager.ADJUST_UNMUTE, 0);
                else am.setStreamMute(st, false);
            } catch (Throwable t) { DiagLog.error(c, "tirar mudo", t); }
            if (am.getStreamVolume(st) == 0 && savedVolume > 0) {
                am.setStreamVolume(st, savedVolume, AudioManager.FLAG_SHOW_UI);
            }
            mutedLegacy = false;
        } else {
            savedVolume = before;
            try {
                if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(st, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
                else am.setStreamMute(st, true);
            } catch (Throwable t) { DiagLog.error(c, "mudo", t); }
            if (!isMuted(c)) {
                // Plano B: volume zero (o valor anterior fica guardado para voltar)
                am.setStreamVolume(st, 0, AudioManager.FLAG_SHOW_UI);
            }
            mutedLegacy = true;
        }
        int afterVol = am.getStreamVolume(st);
        DiagLog.add(c, "Mudo: " + (mutedBefore ? "desligado" : "ligado") + " (volume " + before + " → "
                + afterVol + ", mudo=" + isMuted(c) + ")");
        if (afterVol == before && isMuted(c) == mutedBefore) rootKey(c, 164, "Mudo");
    }

    public static boolean isMuted(Context c) {
        AudioManager am = am(c);
        if (am == null) return false;
        int st = stream(c);
        try {
            if (Build.VERSION.SDK_INT >= 23 && am.isStreamMute(st)) return true;
            return mutedLegacy && am.getStreamVolume(st) == 0;
        } catch (Throwable t) { return false; }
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
