package com.musicaaoligar.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Configurações salvas do app. */
public final class Prefs {
    private static final String FILE = "config";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context c) { return sp(c).getBoolean("enabled", true); }
    public static boolean showBar(Context c) { return sp(c).getBoolean("showBar", true); }
    public static String playlist(Context c) { return sp(c).getString("playlist", ""); }
    /** Espera depois que o tablet liga, antes de ligar o Wi-Fi. */
    public static int bootDelay(Context c) { return sp(c).getInt("bootDelay", 30); }
    /** Espera depois de ligar o Wi-Fi, antes de abrir o Spotify. */
    public static int wifiDelay(Context c) { return sp(c).getInt("wifiDelay", 10); }

    /** Canal de volume que o volante mexe (descoberto no diagnóstico); -1 = desconhecido. */
    public static int volStream(Context c) { return sp(c).getInt("volStream", -1); }
    public static void setVolStream(Context c, int stream) { sp(c).edit().putInt("volStream", stream).apply(); }

    public static void save(Context c, boolean enabled, boolean showBar, String playlist,
                            int bootDelay, int wifiDelay) {
        sp(c).edit()
                .putBoolean("enabled", enabled)
                .putBoolean("showBar", showBar)
                .putString("playlist", playlist == null ? "" : playlist.trim())
                .putInt("bootDelay", Math.max(0, bootDelay))
                .putInt("wifiDelay", Math.max(0, wifiDelay))
                .apply();
    }
}
