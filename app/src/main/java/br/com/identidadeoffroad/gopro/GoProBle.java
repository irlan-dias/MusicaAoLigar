package br.com.identidadeoffroad.gopro;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.UUID;

/** Acorda a câmera por Bluetooth, lê o nome e a senha do Wi-Fi dela e liga esse Wi-Fi. */
@SuppressLint("MissingPermission")
final class GoProBle extends BluetoothGattCallback {
    interface Result { void ready(String ssid, String pass); void fail(String why); void log(String s); }

    private static final UUID SSID = u("0002"), PASS = u("0003"), CMD = u("0072");
    private static UUID u(String s) { return UUID.fromString("b5f9" + s + "-aa8d-11e3-9046-0002a5d5c51b"); }

    private final Context ctx;
    private final Result res;
    private final Handler h = new Handler(Looper.getMainLooper());
    private BluetoothDevice dev;
    private BluetoothGatt gatt;
    private String ssid, pass;
    private int tries;
    private boolean done, closed;

    GoProBle(Context c, Result r) { ctx = c; res = r; }

    void start() {
        try {
            BluetoothManager m = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter a = m == null ? null : m.getAdapter();
            if (a == null || !a.isEnabled()) { finish("Ligue o Bluetooth da central."); return; }
            for (BluetoothDevice d : a.getBondedDevices()) {
                String n = d.getName();
                if (n != null && n.toLowerCase().contains("gopro")) dev = d;
            }
            if (dev == null) { finish("A GoPro não está pareada. Conecte uma vez pelo Quik na central."); return; }
            res.log("Câmera pareada: " + dev.getName());
            h.postDelayed(() -> finish("A câmera não respondeu pelo Bluetooth."), 35000);
            connect();
        } catch (SecurityException e) { finish("Falta a permissão de Bluetooth."); }
    }

    private void connect() {
        if (closed || done) return;
        tries++;
        gatt = dev.connectGatt(ctx, false, this, BluetoothDevice.TRANSPORT_LE);
    }

    @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
        h.post(() -> {
            if (closed || g != gatt) return;
            if (state == 2 && status == 0) { res.log("Bluetooth conectado"); g.discoverServices(); }
            else if (state == 0) {
                g.close();
                gatt = null;
                if (done) return;
                res.log("Bluetooth caiu (código " + status + ")");
                if (tries < 4) h.postDelayed(this::connect, 1200);
                else finish("Não consegui conectar por Bluetooth (código " + status + "). Feche o Quik e tente de novo.");
            }
        });
    }

    private BluetoothGattCharacteristic find(UUID id) {
        for (BluetoothGattService s : gatt.getServices()) {
            BluetoothGattCharacteristic c = s.getCharacteristic(id);
            if (c != null) return c;
        }
        return null;
    }

    private void next(UUID after) {
        if (closed || done || gatt == null) return;
        if (after == null && read(SSID)) return;
        if ((after == null || SSID.equals(after)) && read(PASS)) return;
        if (!CMD.equals(after)) {
            BluetoothGattCharacteristic c = find(CMD);
            if (c != null) {
                c.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                c.setValue(new byte[]{3, 0x17, 1, 1}); // ligar o Wi-Fi da câmera
                if (gatt.writeCharacteristic(c)) return;
            }
            res.log("Comando para ligar o Wi-Fi não aceito");
        }
        finish(null);
    }

    private boolean read(UUID id) {
        BluetoothGattCharacteristic c = find(id);
        return c != null && gatt.readCharacteristic(c);
    }

    @Override public void onServicesDiscovered(BluetoothGatt g, int s) { h.post(() -> next(null)); }

    @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
        byte[] v = c.getValue();
        String t = status == 0 && v != null ? new String(v).replace("\0", "").trim() : null;
        UUID id = c.getUuid();
        h.post(() -> {
            if (SSID.equals(id)) ssid = t; else if (PASS.equals(id)) pass = t;
            if (status != 0) res.log("Leitura do Bluetooth falhou (código " + status + ")");
            next(id);
        });
    }

    @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
        h.post(() -> { res.log("Ligar Wi-Fi da câmera: código " + status); next(CMD); });
    }

    private void finish(String err) {
        if (done || closed) return;
        done = true;
        h.removeCallbacksAndMessages(null);
        if (err != null) { res.fail(err); return; }
        if (ssid == null || ssid.isEmpty() || pass == null || pass.isEmpty()) res.fail("A câmera não informou o Wi-Fi dela.");
        else res.ready(ssid, pass);
    }

    /** Bluetooth e Wi-Fi usam a mesma faixa; durante o vídeo o Bluetooth fala o mínimo. */
    void quiet() {
        if (gatt != null) try { gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER); } catch (Exception ignored) { }
    }

    void close() {
        closed = true;
        h.removeCallbacksAndMessages(null);
        if (gatt != null) try { gatt.disconnect(); gatt.close(); } catch (Exception ignored) { }
        gatt = null;
    }
}
