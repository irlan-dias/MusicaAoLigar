package br.com.identidadeoffroad.gopro;

import java.io.ByteArrayOutputStream;

/** Extrai os quadros H.264 de um fluxo MPEG-TS. Java puro, sem Android, para poder ser testado fora da central. */
final class TsDemux {
    interface Sink { void onFrame(byte[] annexB, long ptsUs); }

    private final Sink sink;
    private int pmtPid = -1, videoPid = -1, lastCc = -1;
    private long pts;
    private boolean inPes, broken;
    private int expected;
    private final ByteArrayOutputStream pes = new ByteArrayOutputStream(64 * 1024);
    long lost;

    TsDemux(Sink s) { sink = s; }

    void feed(byte[] b, int len) {
        int i = 0;
        while (i + 188 <= len) {
            // Aceita cabeçalho extra antes dos pacotes: procura o byte de sincronismo.
            if (b[i] != 0x47 || (i + 188 < len && b[i + 188] != 0x47)) { i++; continue; }
            packet(b, i);
            i += 188;
        }
    }

    private void packet(byte[] b, int o) {
        boolean start = (b[o + 1] & 0x40) != 0;
        int pid = ((b[o + 1] & 0x1F) << 8) | (b[o + 2] & 0xFF);
        int afc = (b[o + 3] >> 4) & 3, cc = b[o + 3] & 15;
        int p = o + 4, end = o + 188;
        if ((afc & 1) == 0) return;
        if (afc == 3) p += 1 + (b[p] & 0xFF);
        if (p >= end) return;
        if (pid == 0 && start) pat(b, p, end);
        else if (pid == pmtPid && start) pmt(b, p, end);
        else if (pid == videoPid) video(b, p, end, start, cc);
    }

    private void pat(byte[] b, int p, int end) {
        p += 1 + (b[p] & 0xFF);
        if (p + 8 > end) return;
        int stop = Math.min(end, p + 3 + (((b[p + 1] & 15) << 8) | (b[p + 2] & 0xFF)) - 4);
        for (int i = p + 8; i + 4 <= stop; i += 4) {
            if ((b[i] | b[i + 1]) != 0) { pmtPid = ((b[i + 2] & 0x1F) << 8) | (b[i + 3] & 0xFF); return; }
        }
    }

    private void pmt(byte[] b, int p, int end) {
        p += 1 + (b[p] & 0xFF);
        if (p + 12 > end) return;
        int stop = Math.min(end, p + 3 + (((b[p + 1] & 15) << 8) | (b[p + 2] & 0xFF)) - 4);
        int i = p + 12 + (((b[p + 10] & 15) << 8) | (b[p + 11] & 0xFF));
        while (i + 5 <= stop) {
            if (b[i] == 0x1B) { videoPid = ((b[i + 1] & 0x1F) << 8) | (b[i + 2] & 0xFF); return; }
            i += 5 + (((b[i + 3] & 15) << 8) | (b[i + 4] & 0xFF));
        }
    }

    private void video(byte[] b, int p, int end, boolean start, int cc) {
        if (lastCc >= 0 && cc == lastCc) return; // repetido
        if (lastCc >= 0 && cc != ((lastCc + 1) & 15)) {
            lost++;
            // Se a perda caiu antes de um novo quadro, o quadro anterior é que ficou incompleto.
            broken = true;
        }
        lastCc = cc;
        if (start) {
            flush();
            if (p + 9 > end || b[p] != 0 || b[p + 1] != 0 || b[p + 2] != 1) return;
            int len = ((b[p + 4] & 0xFF) << 8) | (b[p + 5] & 0xFF), h = b[p + 8] & 0xFF;
            if ((b[p + 7] & 0x80) != 0 && p + 14 <= end) {
                long t = ((long) (b[p + 9] & 0x0E) << 29) | ((b[p + 10] & 0xFFL) << 22) | ((b[p + 11] & 0xFEL) << 14)
                        | ((b[p + 12] & 0xFFL) << 7) | ((b[p + 13] & 0xFEL) >> 1);
                pts = t * 100 / 9;
            }
            expected = len == 0 ? 0 : len - 3 - h;
            inPes = true;
            p += 9 + h;
        }
        if (!inPes) return;
        if (p < end) pes.write(b, p, end - p);
        if (expected > 0 && pes.size() >= expected) flush();
    }

    private void flush() {
        if (inPes && !broken && pes.size() > 0) sink.onFrame(pes.toByteArray(), pts);
        pes.reset();
        inPes = false;
        broken = false;
    }

    /** Devolve o SPS (7) ou PPS (8) com código de início, ou null. */
    static byte[] nal(byte[] f, int type) {
        for (int i = 0; i + 3 < f.length; i++) {
            if (f[i] == 0 && f[i + 1] == 0 && f[i + 2] == 1) {
                if ((f[i + 3] & 31) == type) {
                    int e = i + 3;
                    while (e < f.length && !(e + 2 < f.length && f[e] == 0 && f[e + 1] == 0 && (f[e + 2] == 1 || f[e + 2] == 0))) e++;
                    byte[] r = new byte[e - i + 1];
                    System.arraycopy(f, i, r, 1, e - i);
                    return r;
                }
                i += 2;
            }
        }
        return null;
    }
}
