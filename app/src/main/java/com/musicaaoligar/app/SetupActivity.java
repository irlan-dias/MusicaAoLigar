package com.musicaaoligar.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Tela de ajustes: permissões, calibração dos botões de volume e testes. */
public class SetupActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(20);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, dp(160));

        TextView title = new TextView(this);
        title.setText("Bot Spotify - Ajustes");
        title.setTextSize(24);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(17);
        status.setPadding(0, dp(12), 0, dp(12));
        root.addView(status);

        root.addView(button("1. Permitir \"Sobrepor a outros apps\"", new Runnable() { public void run() {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        } }));
        root.addView(button("2. Ativar \"Bot Spotify\" em Acessibilidade", new Runnable() { public void run() {
            if (enableAccessibilityItself()) return;
            openAccessibilityScreen();
        } }));
        root.addView(button("3. Calibrar botões de volume da barra lateral", new Runnable() { public void run() {
            GestureService g = GestureService.instance;
            if (g == null) { needAcc(); return; }
            g.startCalibration();
            moveTaskToBack(true);
        } }));

        TextView t = new TextView(this);
        t.setText("\nTestes (o volume deve mudar de verdade):");
        root.addView(t);
        root.addView(button("Testar volume +", new Runnable() { public void run() { test(true); } }));
        root.addView(button("Testar volume −", new Runnable() { public void run() { test(false); } }));

        TextView help = new TextView(this);
        help.setText("\nComo funciona: ao tocar em 🔊 ou 🔉 na barra do rodapé, o app desliza da borda direita "
                + "para abrir a barra lateral da central e toca no botão de volume dela, como se fosse o seu dedo.\n\n"
                + "Na calibração: a barra lateral vai abrir sozinha. Toque no VOLUME + dela; ela abre de novo, "
                + "toque no VOLUME −. Pronto.");
        root.addView(help);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean overlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        boolean acc = GestureService.instance != null;
        status.setText((overlay ? "✅" : "❌") + " Sobrepor a outros apps\n"
                + (acc ? "✅" : "❌") + " Acessibilidade ativada\n"
                + (Prefs.calibrated(this) ? "✅ Botões de volume calibrados" : "⚠️ Botões de volume ainda não calibrados"));
    }

    /** Tenta abrir a tela de Acessibilidade do Android por vários caminhos (algumas centrais escondem o menu). */
    private void openAccessibilityScreen() {
        Intent[] tries = new Intent[]{
                new Intent().setComponent(new android.content.ComponentName("com.android.settings",
                        "com.android.settings.Settings$AccessibilitySettingsActivity")),
                new Intent().setComponent(new android.content.ComponentName("com.android.settings",
                        "com.android.settings.SubSettings"))
                        .putExtra(":settings:show_fragment", "com.android.settings.accessibility.AccessibilitySettings"),
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        };
        String[] names = {"caminho 1", "caminho 2", "caminho 3"};
        for (int i = 0; i < tries.length; i++) {
            try {
                startActivity(tries[i].addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Toast.makeText(this, "Abri a Acessibilidade (" + names[i] + "). Procure \"Bot Spotify\" e ative.",
                        Toast.LENGTH_LONG).show();
                return;
            } catch (Exception ignored) { }
        }
        Toast.makeText(this, "Esta central não tem a tela de Acessibilidade. Use a ativação pelo computador (ADB).",
                Toast.LENGTH_LONG).show();
    }

    /**
     * Se a permissão WRITE_SECURE_SETTINGS foi concedida pelo computador (ADB),
     * o app liga a própria acessibilidade, sem precisar do menu.
     */
    private boolean enableAccessibilityItself() {
        if (checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
        try {
            String me = getPackageName() + "/" + GestureService.class.getName();
            String cur = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (cur == null || cur.isEmpty()) cur = me;
            else if (!cur.contains(me)) cur = cur + ":" + me;
            Settings.Secure.putString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, cur);
            Settings.Secure.putInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            Toast.makeText(this, "Acessibilidade ativada automaticamente ✅", Toast.LENGTH_LONG).show();
            status.postDelayed(new Runnable() { public void run() { onResume(); } }, 1500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void test(boolean up) {
        GestureService g = GestureService.instance;
        if (g == null) { needAcc(); return; }
        g.pressVolume(up, 1);
    }

    private void needAcc() {
        Toast.makeText(this, "Faça o passo 2 primeiro (Acessibilidade).", Toast.LENGTH_LONG).show();
    }

    private Button button(String text, final Runnable r) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return b;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
