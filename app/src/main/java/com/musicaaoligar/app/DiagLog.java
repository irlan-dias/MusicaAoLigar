package com.musicaaoligar.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Registro de diagnóstico: cada passo e cada erro ficam salvos e aparecem na tela do app. */
public final class DiagLog {
    private static final String FILE = "diag";
    private static final int MAX = 6000;

    private DiagLog() {}

    public static synchronized void add(Context c, String msg) {
        Log.i("MusicaAoLigar", msg);
        try {
            SharedPreferences sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
            String time = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date());
            String all = sp.getString("log", "") + time + "  " + msg + "\n";
            if (all.length() > MAX) all = all.substring(all.length() - MAX);
            sp.edit().putString("log", all).commit();
        } catch (Throwable ignored) { }
    }

    public static void error(Context c, String where, Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        String s = sw.toString();
        if (s.length() > 700) s = s.substring(0, 700);
        add(c, "ERRO em " + where + ": " + s);
    }

    public static String get(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("log", "");
    }

    public static void clear(Context c) {
        c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** Grava qualquer travamento do app no registro. */
    public static void installCrashHandler(final Context c) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        if (prev instanceof Handler) return;
        Thread.setDefaultUncaughtExceptionHandler(new Handler(c.getApplicationContext(), prev));
    }

    private static final class Handler implements Thread.UncaughtExceptionHandler {
        private final Context c;
        private final Thread.UncaughtExceptionHandler prev;
        Handler(Context c, Thread.UncaughtExceptionHandler prev) { this.c = c; this.prev = prev; }
        @Override public void uncaughtException(Thread t, Throwable e) {
            error(c, "travamento (" + t.getName() + ")", e);
            if (prev != null) prev.uncaughtException(t, e);
        }
    }
}
