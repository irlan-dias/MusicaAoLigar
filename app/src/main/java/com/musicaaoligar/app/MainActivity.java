package com.musicaaoligar.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.graphics.Typeface;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Tela de configuração: permissões, tempos de espera, playlist e barra de controle. */
public class MainActivity extends Activity {
    private TextView status;
    private CheckBox enabled;
    private CheckBox showBar;
    private EditText playlist;
    private EditText bootDelay;
    private EditText wifiDelay;
    private TextView logView;
    private final Handler handler = new Handler();
    private final Runnable refresher = new Runnable() {
        @Override public void run() {
            if (logView != null) logView.setText(DiagLog.get(MainActivity.this));
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DiagLog.installCrashHandler(this);
        int pad = dp(20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Música ao Ligar");
        title.setTextSize(26);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("Quando o tablet ligar: espera, liga o Wi-Fi, abre o Spotify e dá play. "
                + "Uma barra no rodapé controla o som.\n\nFaça os passos 1 e 2 abaixo uma única vez.");
        info.setTextSize(16);
        info.setPadding(0, dp(8), 0, dp(16));
        root.addView(info);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, 0, 0, dp(16));
        root.addView(status);

        root.addView(button("1. Permitir abrir sobre outros apps", new View.OnClickListener() {
            @Override public void onClick(View v) { askOverlay(); }
        }));
        root.addView(button("2. Liberar da economia de bateria", new View.OnClickListener() {
            @Override public void onClick(View v) { askBattery(); }
        }));
        root.addView(button("3. Escolher \"Música ao Ligar\" como tela inicial (detecta quando o carro liga)", new View.OnClickListener() {
            @Override public void onClick(View v) { askHome(); }
        }));

        enabled = check("Tocar música ao ligar o tablet", Prefs.isEnabled(this));
        root.addView(enabled);
        showBar = check("Mostrar barra de controle no rodapé", Prefs.showBar(this));
        root.addView(showBar);

        root.addView(label("Espera depois de ligar o tablet (segundos)"));
        bootDelay = number(Prefs.bootDelay(this));
        root.addView(bootDelay);

        root.addView(label("Espera depois de ligar o Wi-Fi (segundos)"));
        wifiDelay = number(Prefs.wifiDelay(this));
        root.addView(wifiDelay);

        root.addView(label("Link da playlist (opcional). No Spotify: Compartilhar → Copiar link"));
        playlist = new EditText(this);
        playlist.setHint("https://open.spotify.com/playlist/...");
        playlist.setText(Prefs.playlist(this));
        playlist.setSingleLine(true);
        root.addView(playlist);

        root.addView(button("Salvar", new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                Toast.makeText(MainActivity.this, "Salvo!", Toast.LENGTH_SHORT).show();
            }
        }));
        root.addView(button("Testar agora (sem a espera inicial)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                DiagLog.add(MainActivity.this, "--- Botão Testar agora ---");
                try {
                    Intent s = new Intent(MainActivity.this, StartupService.class)
                            .putExtra(StartupService.EXTRA_SKIP_BOOT_DELAY, true);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(s); else startService(s);
                } catch (Throwable t) {
                    DiagLog.error(MainActivity.this, "iniciar teste", t);
                }
                Toast.makeText(MainActivity.this, "Testando... aguarde uns 20 segundos", Toast.LENGTH_LONG).show();
            }
        }));

        root.addView(button("Diagnóstico do volume (toque e use o volume do VOLANTE por 20 s)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(MainActivity.this, "Agora aperte volume + e − no volante algumas vezes (20 s)", Toast.LENGTH_LONG).show();
                Media.diagnoseVolume(MainActivity.this);
            }
        }));

        TextView logTitle = new TextView(this);
        logTitle.setText("Registro (tire um print desta parte se algo falhar):");
        logTitle.setTextSize(16);
        logTitle.setPadding(0, dp(20), 0, dp(6));
        root.addView(logTitle);
        logView = new TextView(this);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(12);
        logView.setTextIsSelectable(true);
        logView.setBackgroundColor(0xFFEEEEEE);
        logView.setPadding(dp(8), dp(8), dp(8), dp(8));
        root.addView(logView);
        root.addView(button("Limpar registro", new View.OnClickListener() {
            @Override public void onClick(View v) {
                DiagLog.clear(MainActivity.this);
                logView.setText("");
            }
        }));

        // Espaço livre no fim para a barra do rodapé não cobrir os botões
        View spacer = new View(this);
        spacer.setMinimumHeight(dp(160));
        root.addView(spacer);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        try {
            ControlBarService.start(this, true);
        } catch (Throwable t) {
            DiagLog.error(this, "iniciar serviço permanente", t);
        }
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresher);
        super.onPause();
    }

    private void save() {
        Prefs.save(this, enabled.isChecked(), showBar.isChecked(), playlist.getText().toString(),
                parse(bootDelay, 30), parse(wifiDelay, 10));
        if (showBar.isChecked()) {
            if (overlayOk()) {
                try { ControlBarService.start(this, true); } catch (Throwable t) { DiagLog.error(this, "iniciar barra", t); }
            }
            else Toast.makeText(this, "Faça o passo 1 para a barra aparecer", Toast.LENGTH_LONG).show();
        } else {
            ControlBarService.stop(this);
            try { ControlBarService.start(this, true); } catch (Throwable t) { DiagLog.error(this, "reiniciar serviço", t); }
        }
    }

    private static int parse(EditText e, int def) {
        try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception ex) { return def; }
    }

    private boolean overlayOk() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
    }

    private boolean batteryOk() {
        if (Build.VERSION.SDK_INT < 23) return true;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void refreshStatus() {
        boolean spotify = getPackageManager().getLaunchIntentForPackage(Media.SPOTIFY) != null;
        status.setText(
                (overlayOk() ? "✅" : "❌") + " Abrir sobre outros apps\n"
                + (batteryOk() ? "✅" : "❌") + " Livre da economia de bateria\n"
                + (spotify ? "✅" : "❌") + " Spotify instalado\n"
                + (HomeProxyActivity.isDefaultHome(this) ? "✅" : "❌") + " Tela inicial = Música ao Ligar"
                + "\n     (depois abre: " + launcherName() + ")");
    }

    private String launcherName() {
        try {
            android.content.ComponentName cn = HomeProxyActivity.realLauncher(this);
            if (cn == null) return "nenhuma encontrada";
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(cn.getPackageName(), 0)) + "";
        } catch (Throwable t) {
            return "?";
        }
    }

    private void askHome() {
        Toast.makeText(this, "Escolha \"Música ao Ligar (tela inicial)\" como padrão", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(Intent.createChooser(i, "Tela inicial"));
            } catch (Throwable t2) {
                DiagLog.error(this, "abrir escolha de tela inicial", t2);
            }
        }
    }

    private void askOverlay() {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        }
    }

    private void askBattery() {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        }
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setPadding(0, dp(12), 0, 0);
        return t;
    }

    private EditText number(int value) {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(value));
        return e;
    }

    private CheckBox check(String text, boolean value) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        c.setTextSize(16);
        c.setChecked(value);
        c.setPadding(0, dp(8), 0, dp(8));
        return c;
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
