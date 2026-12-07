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
            Toast.makeText(SetupActivity.this, "Procure \"Bot Spotify\" na lista, ative e confirme.", Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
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
