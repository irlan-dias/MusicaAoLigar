package com.musicaaoligar.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Serviço de acessibilidade: simula o dedo para
 * 1) deslizar da borda direita (abre a barra lateral da central) e
 * 2) tocar no botão de volume + ou − dela.
 * Também faz a calibração (grava onde ficam esses botões na tela).
 */
public class GestureService extends AccessibilityService {
    static volatile GestureService instance;

    private static final long SWIPE_MS = 250;     // duração do arraste
    private static final long FIRST_TAP_MS = 750; // espera a barra aparecer antes do 1º toque
    private static final long TAP_MS = 60;        // duração de cada toque
    private static final long TAP_GAP_MS = 220;   // intervalo entre toques

    private final Handler main = new Handler(Looper.getMainLooper());
    private View calibView;
    private int calibStep = -1;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    // -------------------------------------------------------------- tela

    private int[] screen() {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        return new int[]{m.widthPixels, m.heightPixels};
    }

    /** Arraste da borda direita para dentro, na altura dos botões de volume. */
    private Path swipePath() {
        int[] s = screen();
        float y = Prefs.point(this, true)[1] * s[1];
        Path p = new Path();
        p.moveTo(s[0] - 1, y);
        p.lineTo(s[0] - Math.min(320, s[0] * 0.25f), y);
        return p;
    }

    // -------------------------------------------------------------- volume

    /** Abre a barra da central e toca 'times' vezes no volume + (up) ou − (!up). */
    public void pressVolume(boolean up, int times) {
        int[] s = screen();
        float[] f = Prefs.point(this, up);
        float x = f[0] * s[0], y = f[1] * s[1];

        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(swipePath(), 0, SWIPE_MS));
        int max = Math.max(1, GestureDescription.getMaxStrokeCount() - 1);
        int n = Math.min(times, max);
        long t = FIRST_TAP_MS;
        for (int i = 0; i < n; i++) {
            b.addStroke(new GestureDescription.StrokeDescription(tapPath(x, y), t, TAP_MS));
            t += TAP_GAP_MS;
        }
        final int rest = times - n;
        final float fx = x, fy = y;
        dispatchGesture(b.build(), new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) {
                if (rest > 0) tapsOnly(fx, fy, rest);
            }
        }, null);
    }

    /** Continua tocando (a barra já está aberta). */
    private void tapsOnly(final float x, final float y, int times) {
        GestureDescription.Builder b = new GestureDescription.Builder();
        int max = GestureDescription.getMaxStrokeCount();
        int n = Math.min(times, max);
        long t = 0;
        for (int i = 0; i < n; i++) {
            b.addStroke(new GestureDescription.StrokeDescription(tapPath(x, y), t, TAP_MS));
            t += TAP_GAP_MS;
        }
        final int rest = times - n;
        dispatchGesture(b.build(), new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) {
                if (rest > 0) tapsOnly(x, y, rest);
            }
        }, null);
    }

    private static Path tapPath(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        return p;
    }

    /** Só abre a barra da central (usado na calibração). */
    private void openBarThen(final Runnable after) {
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(swipePath(), 0, SWIPE_MS));
        dispatchGesture(b.build(), new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) { main.postDelayed(after, 500); }
            @Override public void onCancelled(GestureDescription g) { main.postDelayed(after, 500); }
        }, null);
    }

    // -------------------------------------------------------------- calibração

    public void startCalibration() {
        calibStep = 0;
        removeCalibView();
        toast("Calibrando: a barra lateral vai abrir. Toque no VOLUME + dela.");
        main.postDelayed(new Runnable() {
            @Override public void run() {
                openBarThen(new Runnable() {
                    @Override public void run() { showCalibView("Toque no botão  VOLUME +  da barra lateral"); }
                });
            }
        }, 1500);
    }

    private void showCalibView(String msg) {
        removeCalibView();
        TextView v = new TextView(this);
        v.setText(msg + "\n\n(se a barra sumir, toque fora dela para recomeçar)");
        v.setTextColor(Color.WHITE);
        v.setTextSize(22);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundColor(Color.argb(70, 0, 0, 0));
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) onCalibTouch(e.getRawX(), e.getRawY());
                return true;
            }
        });
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        try {
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, p);
            calibView = v;
        } catch (Exception e) {
            toast("Não consegui mostrar a tela de calibração.");
        }
    }

    private void onCalibTouch(float rx, float ry) {
        int[] s = screen();
        float fx = rx / s[0], fy = ry / s[1];
        removeCalibView();
        if (fx < 0.6f) { // tocou longe da barra: recomeça o passo atual
            final String msg = calibStep == 0 ? "Toque no botão  VOLUME +  da barra lateral"
                    : "Agora toque no botão  VOLUME −  da barra lateral";
            openBarThen(new Runnable() { @Override public void run() { showCalibView(msg); } });
            return;
        }
        if (calibStep == 0) {
            Prefs.setPoint(this, true, fx, fy);
            calibStep = 1;
            openBarThen(new Runnable() {
                @Override public void run() { showCalibView("Agora toque no botão  VOLUME −  da barra lateral"); }
            });
        } else {
            Prefs.setPoint(this, false, fx, fy);
            calibStep = -1;
            toast("Calibração salva! Teste com 🔊 e 🔉 na barra do rodapé.");
        }
    }

    private void removeCalibView() {
        if (calibView != null) {
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(calibView); } catch (Exception ignored) { }
            calibView = null;
        }
    }

    private void toast(final String msg) {
        main.post(new Runnable() {
            @Override public void run() { Toast.makeText(GestureService.this, msg, Toast.LENGTH_LONG).show(); }
        });
    }
}
