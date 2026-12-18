package br.com.identidadeoffroad.gopro;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;

import java.util.List;

/** Entra no Wi-Fi da câmera sem tirar a internet 4G dos outros apps. */
@SuppressWarnings("deprecation")
@SuppressLint("MissingPermission")
final class GoProWifi {
    interface Events { void available(Network n); void lost(Network n); void log(String s); }

    private final ConnectivityManager cm;
    private final WifiManager wm;
    private final Events ev;
    private ConnectivityManager.NetworkCallback watch, ask;
    private final List<WifiManager.WifiLock> locks = new java.util.ArrayList<>();
    private int netId = -1;

    GoProWifi(Context c, Events e) {
        cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        ev = e;
    }

    private ConnectivityManager.NetworkCallback callback() {
        return new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { ev.available(n); }
            @Override public void onLost(Network n) { ev.lost(n); }
            @Override public void onUnavailable() { ev.log("O Android não entrou no Wi-Fi da câmera"); }
        };
    }

    private NetworkRequest.Builder wifi() {
        return new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    void watch() {
        if (!wm.isWifiEnabled()) wm.setWifiEnabled(true);
        watch = callback();
        cm.requestNetwork(wifi().build(), watch);
    }

    /** Desliga a economia de energia do Wi-Fi durante o ao vivo; ela faz o vídeo chegar aos trancos. */
    void fullSpeed() {
        if (!locks.isEmpty()) return;
        int[] modes = Build.VERSION.SDK_INT >= 29
                ? new int[]{WifiManager.WIFI_MODE_FULL_HIGH_PERF, WifiManager.WIFI_MODE_FULL_LOW_LATENCY}
                : new int[]{WifiManager.WIFI_MODE_FULL_HIGH_PERF};
        for (int m : modes) try {
            WifiManager.WifiLock l = wm.createWifiLock(m, "gopro" + m);
            l.setReferenceCounted(false);
            l.acquire();
            locks.add(l);
        } catch (Exception e) { ev.log("Wi-Fi em velocidade máxima: " + e); }
    }

    /** Modo direto. Devolve false se o Android recusar. */
    boolean join(String ssid, String pass) {
        try {
            String q = "\"" + ssid + "\"";
            WifiConfiguration c = new WifiConfiguration();
            c.SSID = q;
            c.preSharedKey = "\"" + pass + "\"";
            int id = wm.addNetwork(c);
            if (id >= 0) netId = id;
            else {
                List<WifiConfiguration> l = wm.getConfiguredNetworks();
                if (l != null) for (WifiConfiguration k : l) if (q.equals(k.SSID)) id = k.networkId;
            }
            if (id < 0) return false;
            wm.disconnect();
            boolean ok = wm.enableNetwork(id, true);
            wm.reconnect();
            return ok;
        } catch (Exception e) { ev.log("Wi-Fi direto: " + e); return false; }
    }

    /** Plano B: o Android mostra uma janela pedindo para confirmar a rede da câmera. */
    void joinAsking(String ssid, String pass) {
        if (Build.VERSION.SDK_INT < 29 || ask != null) return;
        try {
            ask = callback();
            cm.requestNetwork(wifi().setNetworkSpecifier(
                    new WifiNetworkSpecifier.Builder().setSsid(ssid).setWpa2Passphrase(pass).build()).build(), ask, 40000);
        } catch (Exception e) { ask = null; ev.log("Wi-Fi com confirmação: " + e); }
    }

    void close() {
        for (WifiManager.WifiLock l : locks) try { l.release(); } catch (Exception ignored) { }
        locks.clear();
        for (ConnectivityManager.NetworkCallback c : new ConnectivityManager.NetworkCallback[]{watch, ask})
            if (c != null) try { cm.unregisterNetworkCallback(c); } catch (Exception ignored) { }
        watch = ask = null;
        // Esquece só a rede criada por este app e deixa a central voltar ao Wi-Fi normal.
        if (netId >= 0) try { wm.removeNetwork(netId); wm.reconnect(); } catch (Exception ignored) { }
        netId = -1;
    }
}
