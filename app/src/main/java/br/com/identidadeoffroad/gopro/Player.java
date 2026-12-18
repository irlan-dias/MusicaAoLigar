package br.com.identidadeoffroad.gopro;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.net.Network;
import android.os.Process;
import android.view.Surface;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

/**
 * Vídeo ao vivo em duas linhas de trabalho: uma só recebe da câmera (para não perder pacotes)
 * e a outra decodifica e mostra cada quadro na hora certa.
 */
final class Player extends Thread {
    interface Events { void size(int w, int h); void log(String s); void stalled(); void playing(); }

    private static final class Frame {
        final byte[] data; final long pts;
        Frame(byte[] d, long p) { data = d; pts = p; }
    }

    private static final String[] DECODERS = {"c2.android.avc.decoder", "OMX.google.h264.decoder", null};
    private static final int BACKLOG = 45; // 1,5 s de vídeo acumulado: o decodificador não está dando conta
    private final Network net;
    private final Surface surface;
    private final Events ev;
    private final LinkedBlockingDeque<Frame> queue = new LinkedBlockingDeque<>();
    private final Thread decode = new Thread(this::decodeLoop, "decodificador");
    private volatile boolean run = true;
    private volatile DatagramSocket sock;

    // Usados só pela linha do decodificador.
    private MediaCodec codec;
    private int decoder, failures, fedSinceOpen, shownSinceOpen;
    private boolean shown, reorder;
    private long lastPts = -1;
    private Ritmo pace = new Ritmo();
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

    private volatile int received, drawn;

    Player(Network n, Surface s, Events e) { super("recepção"); net = n; surface = s; ev = e; }

    void end() {
        run = false;
        DatagramSocket s = sock;
        if (s != null) s.close();
        decode.interrupt();
        try { join(800); decode.join(1500); } catch (InterruptedException ignored) { }
    }

    @Override public void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        decode.start();
        try (DatagramSocket s = new DatagramSocket(null)) {
            sock = s;
            s.setReuseAddress(true);
            s.setReceiveBufferSize(4 << 20);
            net.bindSocket(s);
            s.bind(new InetSocketAddress(8554));
            s.setSoTimeout(400);
            byte[] ka = "_GPHD_:0:0:2:0.000000\n".getBytes("US-ASCII");
            DatagramPacket keep = new DatagramPacket(ka, ka.length, InetAddress.getByName(GoProApi.IP), 8554);
            byte[] buf = new byte[65536];
            DatagramPacket in = new DatagramPacket(buf, buf.length);
            TsDemux ts = new TsDemux((f, pts) -> { received++; queue.add(new Frame(f, pts)); });
            long nextKeep = 0, last = now(), report = last + 10000, lost = 0, maxGap = 0;
            boolean first = true;
            while (run) {
                long t = now();
                if (t >= nextKeep) {
                    try { s.send(keep); } catch (java.io.IOException e) { if (run) ev.log("Sinal perdido: " + e.getMessage()); }
                    nextKeep = t + 2500;
                }
                if (t >= report) {
                    if (received > 0) ev.log(String.format(Locale.US, "Ao vivo: %.0f quadros/s recebidos, %.0f mostrados, %d falhas de Wi-Fi, maior pausa %d ms, espera %d ms",
                            received / 10.0, drawn / 10.0, ts.lost - lost, maxGap, pace.delayMs()));
                    received = drawn = 0;
                    lost = ts.lost;
                    maxGap = 0;
                    report = t + 10000;
                }
                try {
                    in.setLength(buf.length);
                    s.receive(in);
                    t = now();
                    if (!first) maxGap = Math.max(maxGap, t - last);
                    last = t;
                    if (first) { first = false; ev.log("Vídeo chegando (" + in.getLength() + " bytes)"); }
                    ts.feed(buf, in.getLength());
                } catch (SocketTimeoutException e) {
                    if (now() - last > 5000) { last = now(); ev.stalled(); }
                }
            }
        } catch (Exception e) {
            if (run) ev.log("Erro no vídeo: " + e);
        }
    }

    private static long now() { return System.nanoTime() / 1_000_000; }

    // ---------- decodificador ----------
    private void decodeLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY);
        try {
            while (run) {
                // Espera curta: assim que um quadro fica pronto ele já vai para a tela.
                Frame f = queue.poll(codec == null ? 200 : 4, TimeUnit.MILLISECONDS);
                if (f != null) feed(f);
                drain();
                if (queue.size() > BACKLOG) {
                    queue.clear();
                    failed("lento demais");
                } else if (codec != null && fedSinceOpen > 60 && shownSinceOpen == 0) failed("não mostrou imagem");
            }
        } catch (InterruptedException ignored) {
        } finally { release(); }
    }

    private void feed(Frame f) {
        try {
            if (!reorder && lastPts >= 0 && f.pts < lastPts && lastPts - f.pts < 1_000_000) {
                reorder = true;
                ev.log("Vídeo com quadros fora de ordem");
                release();
            }
            lastPts = f.pts;
            byte[] d = reorder ? f.data : Sps.patchFrame(f.data);
            if (codec == null) {
                byte[] sps = TsDemux.nal(d, 7), pps = TsDemux.nal(d, 8);
                if (sps == null || pps == null) return;
                open(sps, pps);
            }
            // Não descarta: um quadro perdido estraga todos os seguintes.
            int i;
            while ((i = codec.dequeueInputBuffer(4000)) < 0) {
                drain();
                if (!run || codec == null || queue.size() > BACKLOG) return;
            }
            ByteBuffer b = codec.getInputBuffer(i);
            b.clear();
            int len = d.length <= b.capacity() ? d.length : 0;
            b.put(d, 0, len);
            codec.queueInputBuffer(i, 0, len, f.pts, 0);
            fedSinceOpen++;
        } catch (Exception e) { failed(e.toString()); }
    }

    private void open(byte[] sps, byte[] pps) throws Exception {
        String name = DECODERS[decoder];
        codec = name == null ? MediaCodec.createDecoderByType("video/avc") : MediaCodec.createByCodecName(name);
        MediaFormat m = MediaFormat.createVideoFormat("video/avc", 848, 480);
        m.setByteBuffer("csd-0", ByteBuffer.wrap(sps));
        m.setByteBuffer("csd-1", ByteBuffer.wrap(pps));
        m.setInteger("low-latency", 1);
        m.setInteger("priority", 0);
        m.setInteger("max-input-size", 1 << 20);
        codec.configure(m, surface, null, 0);
        codec.start();
        fedSinceOpen = shownSinceOpen = 0;
        pace = new Ritmo();
        ev.log("Decodificador: " + codec.getName());
    }

    private void drain() {
        if (codec == null) return;
        try {
            int o;
            while ((o = codec.dequeueOutputBuffer(info, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat m = codec.getOutputFormat();
                    int w = m.getInteger("width"), h = m.getInteger("height");
                    if (m.containsKey("crop-right")) {
                        w = m.getInteger("crop-right") - m.getInteger("crop-left") + 1;
                        h = m.getInteger("crop-bottom") - m.getInteger("crop-top") + 1;
                    }
                    ev.size(w, h);
                } else if (o >= 0) {
                    codec.releaseOutputBuffer(o, pace.show(info.presentationTimeUs, System.nanoTime()));
                    drawn++;
                    shownSinceOpen++;
                    if (!shown) { shown = true; ev.playing(); }
                }
            }
        } catch (IllegalStateException e) { failed(e.toString()); }
    }

    private void failed(String why) {
        if (!run) return;
        release();
        if (failures++ < 10) ev.log("Decodificador trocado: " + why);
        decoder = (decoder + 1) % DECODERS.length;
    }

    private void release() {
        MediaCodec c = codec;
        codec = null;
        if (c == null) return;
        try { c.stop(); } catch (Exception ignored) { }
        try { c.release(); } catch (Exception ignored) { }
    }
}
