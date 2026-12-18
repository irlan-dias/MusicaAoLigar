package br.com.identidadeoffroad.gopro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static final int RED = 0xFFE01B22, PANEL = 0xCC151515;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final StringBuilder logText = new StringBuilder();
    private ExecutorService io;
    private SharedPreferences prefs;
    private GoProWifi wifi;
    private GoProBle ble;
    private GoProApi api;
    private Network net;
    private Player player;
    private int session;          // muda a cada tentativa, para ignorar respostas antigas
    private boolean surfaceOk, recording, inWifiSettings, askedPerms;
    private int mode = -1, sub = -1;
    private JSONObject current = new JSONObject();
    private String ssid, pass;

    private FrameLayout root;
    private SurfaceView video;
    private TextView info, time, message;
    private LinearLayout messageBox, modesBar, controls;
    private HorizontalScrollView modesScroll;
    private View shutter;
    private Button manual;
    private int vw = 16, vh = 9;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            StringWriter w = new StringWriter();
            e.printStackTrace(new PrintWriter(w));
            prefs.edit().putString("crash", w.toString()).commit();
            if (old != null) old.uncaughtException(t, e);
        });
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        build();
        String crash = prefs.getString("crash", null);
        if (crash != null) {
            prefs.edit().remove("crash").apply();
            log("Erro da última vez:\n" + crash);
            showLog();
        }
    }

    // ---------- tela ----------
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable box(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView text(int sp) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        t.setShadowLayer(4, 0, 0, Color.BLACK);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button x = new Button(this);
        x.setText(s);
        x.setAllCaps(false);
        x.setTextColor(Color.WHITE);
        x.setTextSize(14);
        x.setMinWidth(0);
        x.setMinimumWidth(0);
        x.setPadding(dp(12), 0, dp(12), 0);
        x.setBackground(box(PANEL, 10));
        x.setOnClickListener(l);
        return x;
    }

    private FrameLayout.LayoutParams at(int w, int hh, int g, int l, int t, int r, int b) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, hh, g);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private void build() {
        final int W = -2;
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new SurfaceView(this);
        video.getHolder().addCallback(this);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        root.addOnLayoutChangeListener((v, l, t, r, b, a1, a2, a3, a4) -> {
            if (r - l != a3 - a1 || b - t != a4 - a2) h.post(this::fit);
        });

        info = text(15);
        info.setPadding(dp(12), dp(6), dp(12), dp(6));
        info.setBackground(box(PANEL, 10));
        info.setText("GoPro ao Vivo");
        root.addView(info, at(W, W, Gravity.TOP | Gravity.START, 12, 10, 0, 0));
        time = text(20);
        time.setPadding(dp(14), dp(4), dp(14), dp(4));
        time.setBackground(box(RED, 10));
        time.setVisibility(View.GONE);
        root.addView(time, at(W, W, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0));

        LinearLayout top = new LinearLayout(this);
        top.addView(button("Mídia", v -> openQuik()), row());
        top.addView(button("Mais", v -> more()), row());
        root.addView(top, at(W, W, Gravity.TOP | Gravity.END, 0, 10, 12, 0));

        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams c = new LinearLayout.LayoutParams(dp(92), dp(44));
        c.bottomMargin = dp(12);
        controls.addView(button("Ajustes", v -> settings(mode)), c);
        FrameLayout ring = new FrameLayout(this);
        GradientDrawable rg = box(0x66000000, 50);
        rg.setStroke(dp(4), Color.WHITE);
        ring.setBackground(rg);
        shutter = new View(this);
        ring.addView(shutter, new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER));
        ring.setOnClickListener(v -> shoot());
        ring.setContentDescription("Gravar ou fotografar");
        controls.addView(ring, new LinearLayout.LayoutParams(dp(84), dp(84)));
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(dp(92), dp(44));
        c2.topMargin = dp(12);
        controls.addView(button("Marcar", v -> send("Momento marcado", "storage/tag_moment")), c2);
        root.addView(controls, at(W, W, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout zoomBox = new LinearLayout(this);
        zoomBox.setGravity(Gravity.CENTER_VERTICAL);
        zoomBox.setPadding(dp(10), 0, 0, 0);
        zoomBox.setBackground(box(PANEL, 10));
        TextView z = text(14);
        z.setText("Zoom");
        zoomBox.addView(z);
        SeekBar zoom = new SeekBar(this);
        zoom.setMax(100);
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { send(null, "digital_zoom?range_pcent=" + s.getProgress()); }
        });
        zoomBox.addView(zoom, new LinearLayout.LayoutParams(dp(130), dp(44)));
        bottom.addView(zoomBox);
        modesScroll = new HorizontalScrollView(this);
        modesScroll.setHorizontalScrollBarEnabled(false);
        modesBar = new LinearLayout(this);
        modesScroll.addView(modesBar);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, W, 1);
        mp.leftMargin = dp(10);
        bottom.addView(modesScroll, mp);
        root.addView(bottom, at(-1, W, Gravity.BOTTOM, 12, 0, 12, 10));

        messageBox = new LinearLayout(this);
        messageBox.setOrientation(LinearLayout.VERTICAL);
        messageBox.setGravity(Gravity.CENTER);
        messageBox.setPadding(dp(20), dp(14), dp(20), dp(14));
        messageBox.setBackground(box(0xE6151515, 14));
        message = text(17);
        message.setGravity(Gravity.CENTER);
        message.setMaxWidth(dp(420));
        messageBox.addView(message);
        LinearLayout acts = new LinearLayout(this);
        acts.setPadding(0, dp(12), 0, 0);
        Button retry = button("Tentar de novo", v -> restart());
        retry.setBackground(box(RED, 10));
        acts.addView(retry, row());
        manual = button("Abrir Wi-Fi", v -> {
            inWifiSettings = true;
            try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
            catch (Exception e) { inWifiSettings = false; toast("Abra o Wi-Fi pelos ajustes do aparelho"); }
        });
        acts.addView(manual, row());
        acts.addView(button("Registro", v -> showLog()), row());
        messageBox.addView(acts);
        root.addView(messageBox, at(W, W, Gravity.CENTER, 0, 0, 0, 0));
        setContentView(root);
        drawShutter();
        live(false);
    }

    private LinearLayout.LayoutParams row() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(44));
        p.leftMargin = dp(8);
        return p;
    }

    private void fit() {
        int w = root.getWidth(), hh = root.getHeight();
        if (w == 0 || hh == 0) return;
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) video.getLayoutParams();
        if ((long) w * vh > (long) hh * vw) { p.height = hh; p.width = hh * vw / vh; }
        else { p.width = w; p.height = w * vh / vw; }
        video.setLayoutParams(p);
    }

    private void drawShutter() {
        shutter.setBackground(box(RED, recording ? 8 : 40));
        shutter.setScaleX(recording ? .65f : 1);
        shutter.setScaleY(recording ? .65f : 1);
    }

    private void live(boolean on) {
        controls.setAlpha(on ? 1 : .35f);
        modesScroll.setAlpha(on ? 1 : .35f);
    }

    private void say(String s) {
        message.setText(s);
        messageBox.setVisibility(s == null ? View.GONE : View.VISIBLE);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void log(String s) {
        h.post(() -> {
            logText.append(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date())).append("  ").append(s).append('\n');
            if (logText.length() > 20000) logText.delete(0, 5000);
        });
    }

    private void showLog() {
        h.post(() -> {
            if (isFinishing()) return;
            new AlertDialog.Builder(this).setTitle("Registro (" + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ")")
                    .setMessage(logText.toString()).setPositiveButton("Fechar", null)
                    .setNeutralButton("Compartilhar", (d, w) -> {
                        try {
                            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, logText.toString()), "Enviar registro"));
                        } catch (Exception e) { toast("Nenhum app para compartilhar"); }
                    }).show();
        });
    }

    // ---------- conexão ----------
    @Override protected void onStart() {
        super.onStart();
        if (inWifiSettings) { inWifiSettings = false; if (wifi != null) return; }
        if (!askedPerms) {
            askedPerms = true;
            List<String> need = new ArrayList<>();
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            if (Build.VERSION.SDK_INT >= 31) {
                need.add(Manifest.permission.BLUETOOTH_CONNECT);
                need.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            need.removeIf(p -> checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED);
            if (!need.isEmpty()) { say("Aceite as permissões para conectar à câmera."); requestPermissions(need.toArray(new String[0]), 1); return; }
        }
        restart();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        for (int i = 0; i < p.length && i < r.length; i++)
            if (r[i] != 0) log("Permissão negada: " + p[i]);
        if (wifi == null) restart();
    }

    @Override protected void onStop() {
        super.onStop();
        if (!inWifiSettings) disconnect();
    }

    @Override protected void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        session++;
        h.removeCallbacksAndMessages(null);
        stopPlayer();
        if (ble != null) ble.close();
        ble = null;
        final GoProApi a = api;
        final GoProWifi w = wifi;
        api = null; net = null; wifi = null;
        if (io != null) {
            // Para só a transmissão; uma gravação em andamento continua na câmera.
            io.execute(() -> {
                if (a != null) try { a.stream("stop"); } catch (Exception ignored) { }
                if (w != null) w.close();
            });
            io.shutdown();
        } else if (w != null) w.close();
        io = null;
        live(false);
    }

    private void run(Runnable r) {
        ExecutorService e = io;
        if (e != null) try { e.execute(r); } catch (RejectedExecutionException ignored) { }
    }

    private void restart() {
        disconnect();
        final int s = session;
        io = Executors.newSingleThreadExecutor();
        manual.setVisibility(View.GONE);
        say("Procurando a GoPro...");
        log("--- nova conexão ---");
        wifi = new GoProWifi(this, new GoProWifi.Events() {
            @Override public void available(Network n) { h.post(() -> { if (s == session) probe(n, s, 0); }); }
            @Override public void lost(Network n) {
                h.post(() -> {
                    if (s != session || !n.equals(net)) return;
                    log("Wi-Fi da câmera caiu");
                    say("A conexão com a câmera caiu. Reconectando...");
                    disconnect();
                    h.postDelayed(MainActivity.this::restart, 2000);
                });
            }
            @Override public void log(String t) { MainActivity.this.log(t); }
        });
        try { wifi.watch(); } catch (Exception e) { log("Wi-Fi: " + e); }
        h.postDelayed(() -> { if (net == null) bluetooth(s); }, 2500);
    }

    private void bluetooth(int s) {
        say("Acordando a câmera por Bluetooth...");
        ble = new GoProBle(this, new GoProBle.Result() {
            @Override public void ready(String n, String p) {
                if (s != session || net != null) return;
                ssid = n; pass = p;
                log("Rede da câmera: " + n);
                say("Entrando no Wi-Fi da câmera...");
                h.postDelayed(() -> join(s), 3000);
                h.postDelayed(() -> { if (net == null) { log("Pedindo confirmação ao Android"); wifi.joinAsking(ssid, pass); } }, 18000);
                h.postDelayed(() -> { if (net == null) askManual(); }, 60000);
            }
            @Override public void fail(String why) {
                if (s != session || net != null) return;
                log(why);
                say(why + "\n\nOu ligue o Wi-Fi da câmera e conecte por \"Abrir Wi-Fi\".");
                manual.setVisibility(View.VISIBLE);
            }
            @Override public void log(String t) { MainActivity.this.log(t); }
        });
        ble.start();
    }

    private void join(int s) {
        if (s != session || net != null) return;
        boolean ok = wifi.join(ssid, pass);
        log("Entrar direto no Wi-Fi: " + (ok ? "aceito" : "recusado"));
        if (!ok) wifi.joinAsking(ssid, pass);
    }

    private void askManual() {
        say("Não entrou sozinho no Wi-Fi da câmera. Toque em \"Abrir Wi-Fi\", conecte e volte aqui.\n\nRede: " + ssid + "\nSenha: " + pass);
        manual.setVisibility(View.VISIBLE);
    }

    /** Confere se esta rede Wi-Fi é mesmo a da câmera. */
    private void probe(Network n, int s, int attempt) {
        if (net != null) return;
        run(() -> {
            GoProApi a = new GoProApi(n);
            try {
                JSONObject st = a.status();
                h.post(() -> { if (s == session && net == null) connected(n, a, st, s); });
            } catch (Exception e) {
                if (attempt < 3) h.post(() -> { if (s == session) h.postDelayed(() -> { if (s == session) probe(n, s, attempt + 1); }, 1500); });
                else log("Este Wi-Fi não é o da câmera, ou ela não respondeu: " + e.getMessage());
            }
        });
    }

    private void connected(Network n, GoProApi a, JSONObject st, int s) {
        net = n;
        api = a;
        log("Câmera conectada");
        say("Abrindo a imagem...");
        manual.setVisibility(View.GONE);
        live(true);
        update(st);
        wifi.fullSpeed();
        if (ble != null) ble.quiet();
        run(() -> {
            quality(a);
            try { a.stream("restart"); } catch (Exception e) { log("Iniciar vídeo: " + e.getMessage()); }
            h.post(() -> { if (s == session) startPlayer(); });
            try { a.loadSchema(); log("Menus da câmera carregados"); }
            catch (Exception e) { log("Menus da câmera: " + e); }
            h.post(() -> { if (s == session) { fillModes(); poll(s); } });
        });
    }

    // ---------- qualidade do ao vivo ----------
    private static final String[] QUALITY = {"Mais fluida (imagem mais simples)", "Equilibrada", "Mais nítida (pode travar)"};
    private static final int[][] QUALITY_SET = {{4, 1000000}, {4, 2000000}, {7, 4000000}}; // tamanho e taxa

    /** Só muda a imagem enviada ao app; o vídeo gravado no cartão continua igual. */
    private void quality(GoProApi a) {
        int[] q = QUALITY_SET[prefs.getInt("quality", 1)];
        try { a.setting(64, q[0]); } catch (Exception e) { log("Tamanho do ao vivo: " + e.getMessage()); }
        try { a.setting(62, q[1]); } catch (Exception e) { log("Taxa do ao vivo: " + e.getMessage()); }
    }

    private void chooseQuality() {
        new AlertDialog.Builder(this).setTitle("Qualidade do ao vivo")
                .setSingleChoiceItems(QUALITY, prefs.getInt("quality", 1), (d, i) -> {
                    d.dismiss();
                    prefs.edit().putInt("quality", i).apply();
                    GoProApi a = api;
                    if (a == null) return;
                    toast("Reiniciando a imagem...");
                    run(() -> {
                        quality(a);
                        try { a.stream("restart"); } catch (Exception e) { log("Reiniciar vídeo: " + e.getMessage()); }
                    });
                }).setNegativeButton("Fechar", null).show();
    }

    private void poll(int s) {
        GoProApi a = api;
        if (s != session || a == null) return;
        run(() -> {
            JSONObject j = null;
            try { j = a.status(); } catch (Exception ignored) { }
            final JSONObject st = j;
            h.post(() -> {
                if (s != session) return;
                if (st != null) update(st);
                h.postDelayed(() -> poll(s), recording ? 1500 : 3000);
            });
        });
    }

    // ---------- vídeo ----------
    private void startPlayer() {
        if (player != null || !surfaceOk || net == null || api == null) return;
        final int s = session;
        final GoProApi a = api;
        player = new Player(net, video.getHolder().getSurface(), new Player.Events() {
            @Override public void size(int w, int hh) { h.post(() -> { if (w > 0 && hh > 0) { vw = w; vh = hh; fit(); } }); MainActivity.this.log("Imagem " + w + "x" + hh); }
            @Override public void log(String t) { MainActivity.this.log(t); }
            @Override public void playing() { h.post(() -> { if (s == session) say(null); }); }
            @Override public void stalled() {
                MainActivity.this.log("Sem imagem há 5 s");
                h.post(() -> {
                    if (s != session) return;
                    if (recording) { toast("Gravando. A câmera pausou a imagem ao vivo."); return; }
                    run(() -> { try { a.stream("restart"); } catch (Exception e) { MainActivity.this.log("Reiniciar vídeo: " + e.getMessage()); } });
                });
            }
        });
        player.start();
    }

    private void stopPlayer() {
        if (player != null) player.end();
        player = null;
    }

    @Override public void surfaceCreated(SurfaceHolder s) { surfaceOk = true; startPlayer(); }
    @Override public void surfaceChanged(SurfaceHolder s, int f, int w, int hh) { }
    @Override public void surfaceDestroyed(SurfaceHolder s) { surfaceOk = false; stopPlayer(); }

    // ---------- comandos ----------
    private boolean ready() {
        if (api != null) return true;
        toast("A câmera ainda não está conectada");
        return false;
    }

    private void send(String ok, String... cmds) {
        if (!ready()) return;
        GoProApi a = api;
        final int s = session;
        run(() -> {
            try {
                for (String c : cmds) a.command(c);
                if (ok != null) h.post(() -> toast(ok));
                // Mostra logo o novo estado, sem esperar a próxima consulta.
                h.postDelayed(() -> { if (s == session) run(() -> {
                    try { JSONObject st = a.status(); h.post(() -> { if (s == session) update(st); }); } catch (Exception ignored) { }
                }); }, 400);
            } catch (Exception e) {
                log("Comando: " + e.getMessage());
                h.post(() -> toast("A câmera não aceitou o comando"));
            }
        });
    }

    private void shoot() { send(null, "shutter?p=" + (recording ? 0 : 1)); }

    private void update(JSONObject j) {
        JSONObject st = j.optJSONObject("status"), set = j.optJSONObject("settings");
        if (st == null) return;
        if (set != null) current = set;
        boolean rec = st.optInt("10") == 1;
        int m = st.optInt("43", -1), sb = st.optInt("44", -1);
        if (rec != recording) { recording = rec; drawShutter(); }
        if (m != mode || sb != sub) { mode = m; sub = sb; markMode(); }
        int sec = st.optInt("13");
        time.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
        time.setVisibility(rec ? View.VISIBLE : View.GONE);
        int pct = st.optInt("70", -1), bars = st.optInt("2", -1);
        String bat = pct > 0 && pct <= 100 ? pct + "%" : bars == 4 ? "carregando" : bars < 0 ? "?" : bars + "/3";
        int left = st.optInt("35", -1), photos = st.optInt("34", -1);
        String space = st.optInt("33", 0) != 0 ? "Sem cartão"
                : mode == 0 ? (left < 0 ? "" : "Restam " + left / 3600 + "h" + String.format(Locale.US, "%02d", left / 60 % 60))
                : photos < 0 ? "" : "Restam " + photos + " fotos";
        info.setText("Bateria " + bat + "   " + space);
    }

    private void fillModes() {
        modesBar.removeAllViews();
        if (api == null) return;
        for (GoProApi.Mode m : api.modes()) {
            Button b = button(Nomes.pt(m.name), v -> {
                if (recording) { toast("Pare a gravação antes de trocar o modo"); return; }
                send(null, "sub_mode?mode=" + m.mode + "&sub_mode=" + m.sub);
            });
            b.setTag(m);
            modesBar.addView(b, row());
        }
        markMode();
    }

    private void markMode() {
        for (int i = 0; i < modesBar.getChildCount(); i++) {
            View v = modesBar.getChildAt(i);
            GoProApi.Mode m = (GoProApi.Mode) v.getTag();
            boolean on = m.mode == mode && m.sub == sub;
            v.setBackground(box(on ? RED : PANEL, 10));
            if (on) modesScroll.post(() -> modesScroll.smoothScrollTo(Math.max(0, v.getLeft() - dp(80)), 0));
        }
    }

    private void settings(int which) {
        if (!ready()) return;
        if (recording) { toast("Pare a gravação antes de mudar os ajustes"); return; }
        List<JSONObject> l = api.settings(which);
        if (l.isEmpty()) { toast("A câmera não informou os ajustes"); return; }
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) {
            JSONObject s = l.get(i);
            names[i] = Nomes.pt(s.optString("display_name")) + ":  " + value(s);
        }
        new AlertDialog.Builder(this).setTitle(which < 0 ? "Preferências da câmera" : "Ajustes do modo")
                .setItems(names, (d, i) -> choose(l.get(i), which)).setNegativeButton("Fechar", null).show();
    }

    private String value(JSONObject s) {
        int v = current.optInt("" + s.optInt("id"), -999);
        for (int i = 0; i < s.optJSONArray("options").length(); i++) {
            JSONObject o = s.optJSONArray("options").optJSONObject(i);
            if (o.optInt("value") == v) return Nomes.pt(o.optString("display_name"));
        }
        return "-";
    }

    private void choose(JSONObject s, int which) {
        if (!ready()) return;
        List<JSONObject> o = api.options(s, current);
        String[] names = new String[o.size()];
        int sel = -1, id = s.optInt("id");
        for (int i = 0; i < names.length; i++) {
            names[i] = Nomes.pt(o.get(i).optString("display_name"));
            if (o.get(i).optInt("value") == current.optInt("" + id, -999)) sel = i;
        }
        new AlertDialog.Builder(this).setTitle(Nomes.pt(s.optString("display_name")))
                .setSingleChoiceItems(names, sel, (d, i) -> {
                    d.dismiss();
                    GoProApi a = api;
                    if (a == null) return;
                    int v = o.get(i).optInt("value"), ss = session;
                    run(() -> {
                        try {
                            a.setting(id, v);
                            JSONObject st = a.status();
                            h.post(() -> { if (ss == session) { update(st); settings(which); } });
                        } catch (Exception e) {
                            log("Ajuste " + id + "=" + v + ": " + e.getMessage());
                            h.post(() -> toast("A câmera não aceitou esse ajuste"));
                        }
                    });
                }).setNegativeButton("Voltar", (d, i) -> settings(which)).show();
    }

    private void more() {
        String[] it = {"Qualidade do ao vivo", "Preferências da câmera", "Localizar câmera (bipe)", "Parar o bipe", "Desligar câmera", "Reconectar", "Registro"};
        new AlertDialog.Builder(this).setItems(it, (d, i) -> {
            if (i == 0) chooseQuality();
            else if (i == 1) settings(-1);
            else if (i == 2) send("A câmera está apitando", "system/locate?p=1");
            else if (i == 3) send(null, "system/locate?p=0");
            else if (i == 4) new AlertDialog.Builder(this).setMessage("Desligar a câmera?")
                    .setPositiveButton("Desligar", (x, y) -> send("Desligando", "system/sleep")).setNegativeButton("Cancelar", null).show();
            else if (i == 5) restart();
            else showLog();
        }).show();
    }

    private void openQuik() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.gopro.smarty");
        if (i == null) toast("O Quik não está instalado"); else startActivity(i);
    }
}
