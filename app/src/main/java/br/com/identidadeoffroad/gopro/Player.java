package br.com.identidadeoffroad.gopro;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.net.Network;
import android.view.Surface;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;

/** Recebe o vídeo da câmera e desenha na tela. Começa pelo decodificador por software, o mais compatível. */
final class Player extends Thread {
    interface Events { void size(int w, int h); void log(String s); void stalled(); void playing(); }

    private static final String[] DECODERS = {"c2.android.avc.decoder", "OMX.google.h264.decoder", null};
    private final Network net;
    private final Surface surface;
    private final Events ev;
    private volatile boolean run = true;
    private MediaCodec codec;
    private int decoder, failures;
    private boolean shown;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

    Player(Network n, Surface s, Events e) { super("video"); net = n; surface = s; ev = e; }

    void end() {
        run = false;
        interrupt();
        try { join(1500); } catch (InterruptedException ignored) { }
    }

    @Override public void run() {
        DatagramSocket sock = null;
        try {
            sock = new DatagramSocket(null);
            sock.setReuseAddress(true);
            sock.setReceiveBufferSize(1 << 20);
            net.bindSocket(sock);
            sock.bind(new InetSocketAddress(8554));
            sock.setSoTimeout(400);
            byte[] ka = "_GPHD_:0:0:2:0.000000\n".getBytes("US-ASCII");
            DatagramPacket keep = new DatagramPacket(ka, ka.length, InetAddress.getByName(GoProApi.IP), 8554);
            byte[] buf = new byte[65536];
            DatagramPacket in = new DatagramPacket(buf, buf.length);
            TsDemux ts = new TsDemux(this::frame);
            long nextKeep = 0, last = System.currentTimeMillis();
            boolean first = true;
            while (run) {
                long now = System.currentTimeMillis();
                if (now >= nextKeep) {
                    try { sock.send(keep); } catch (java.io.IOException e) { ev.log("Sinal perdido: " + e.getMessage()); }
                    nextKeep = now + 2500;
                }
                try {
                    in.setLength(buf.length);
                    sock.receive(in);
                    last = System.currentTimeMillis();
                    if (first) { first = false; ev.log("Vídeo chegando (" + in.getLength() + " bytes)"); }
                    ts.feed(buf, in.getLength());
                } catch (SocketTimeoutException e) {
                    if (now - last > 5000) { last = now; ev.stalled(); }
                }
                drain();
            }
        } catch (Exception e) {
            if (run) ev.log("Erro no vídeo: " + e);
        } finally {
            if (sock != null) sock.close();
            release();
        }
    }

    private void frame(byte[] f, long pts) {
        try {
            if (codec == null) {
                byte[] sps = TsDemux.nal(f, 7), pps = TsDemux.nal(f, 8);
                if (sps == null || pps == null) return;
                open(sps, pps);
            }
            int i = codec.dequeueInputBuffer(20000);
            if (i < 0) return;
            ByteBuffer b = codec.getInputBuffer(i);
            b.clear();
            if (f.length > b.capacity()) { codec.queueInputBuffer(i, 0, 0, pts, 0); return; }
            b.put(f);
            codec.queueInputBuffer(i, 0, f.length, pts, 0);
            drain();
        } catch (Exception e) { failed(e); }
    }

    private void open(byte[] sps, byte[] pps) throws Exception {
        String name = DECODERS[decoder];
        codec = name == null ? MediaCodec.createDecoderByType("video/avc") : MediaCodec.createByCodecName(name);
        MediaFormat m = MediaFormat.createVideoFormat("video/avc", 848, 480);
        m.setByteBuffer("csd-0", ByteBuffer.wrap(sps));
        m.setByteBuffer("csd-1", ByteBuffer.wrap(pps));
        m.setInteger("low-latency", 1);
        codec.configure(m, surface, null, 0);
        codec.start();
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
                    codec.releaseOutputBuffer(o, true);
                    if (!shown) { shown = true; ev.playing(); }
                }
            }
        } catch (IllegalStateException e) { failed(e); }
    }

    private void failed(Exception e) {
        if (!run) return;
        release();
        if (failures++ < 10) ev.log("Decodificador falhou: " + e);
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
