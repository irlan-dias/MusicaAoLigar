package com.musicaaoligar.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Posições (em fração da tela, 0 a 1) dos botões de volume da barra lateral da central.
 * Os valores padrão foram estimados pela foto; a calibração grava os valores reais.
 */
public final class Prefs {
    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("bot", Context.MODE_PRIVATE);
    }

    /** Ponto do botão: up = volume +, senão volume −. Retorna {x, y} em fração da tela. */
    public static float[] point(Context c, boolean up) {
        SharedPreferences s = sp(c);
        if (up) return new float[]{s.getFloat("upX", 0.95f), s.getFloat("upY", 0.47f)};
        return new float[]{s.getFloat("downX", 0.95f), s.getFloat("downY", 0.555f)};
    }

    public static void setPoint(Context c, boolean up, float x, float y) {
        sp(c).edit()
                .putFloat(up ? "upX" : "downX", x)
                .putFloat(up ? "upY" : "downY", y)
                .putBoolean("calibrated", true)
                .apply();
    }

    public static boolean calibrated(Context c) { return sp(c).getBoolean("calibrated", false); }

    public static boolean muted(Context c) { return sp(c).getBoolean("muted", false); }
    public static void setMuted(Context c, boolean m) { sp(c).edit().putBoolean("muted", m).apply(); }

    public static boolean accHintShown(Context c) { return sp(c).getBoolean("accHint", false); }
    public static void setAccHintShown(Context c) { sp(c).edit().putBoolean("accHint", true).apply(); }
}
