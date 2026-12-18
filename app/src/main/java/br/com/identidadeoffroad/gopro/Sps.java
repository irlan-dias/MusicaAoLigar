package br.com.identidadeoffroad.gopro;

import java.io.ByteArrayOutputStream;

/**
 * Avisa ao decodificador que o vídeo não tem quadros fora de ordem. Sem isso ele segura vários quadros
 * antes de mostrar o primeiro, e a imagem fica atrasada. Se algo no cabeçalho for desconhecido, não mexe.
 */
final class Sps {
    private final byte[] in;
    private int pos;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private int cur, n;

    private Sps(byte[] rbsp) { in = rbsp; }

    /** Troca todos os SPS de um quadro Annex B. */
    static byte[] patchFrame(byte[] f) {
        ByteArrayOutputStream o = null;
        int copied = 0;
        for (int i = 0; i + 3 < f.length; i++) {
            if (f[i] != 0 || f[i + 1] != 0 || f[i + 2] != 1) continue;
            int type = f[i + 3] & 31;
            if (type == 1 || type == 5) break; // já é imagem; os cabeçalhos vêm antes
            if (type == 7) {
                int s = i + 3, e = s;
                while (e < f.length && !(e + 2 < f.length && f[e] == 0 && f[e + 1] == 0 && (f[e + 2] & 0xFE) == 0)) e++;
                byte[] nal = new byte[e - s];
                System.arraycopy(f, s, nal, 0, nal.length);
                byte[] p = patch(nal);
                if (o == null) o = new ByteArrayOutputStream(f.length + 32);
                o.write(f, copied, s - copied);
                o.write(p, 0, p.length);
                copied = e;
                i = e - 1;
            } else i += 2;
        }
        if (o == null) return f;
        o.write(f, copied, f.length - copied);
        return o.toByteArray();
    }

    static byte[] patch(byte[] nal) {
        try {
            byte[] r = new byte[nal.length];
            int len = 0, zeros = 0;
            for (byte b : nal) {
                if (zeros >= 2 && b == 3) { zeros = 0; continue; }
                zeros = b == 0 ? zeros + 1 : 0;
                r[len++] = b;
            }
            byte[] rbsp = new byte[len];
            System.arraycopy(r, 0, rbsp, 0, len);
            byte[] p = new Sps(rbsp).rewrite();
            if (p == null) return nal;
            ByteArrayOutputStream o = new ByteArrayOutputStream(p.length + 8);
            zeros = 0;
            for (byte b : p) {
                if (zeros >= 2 && (b & 0xFC) == 0) { o.write(3); zeros = 0; }
                o.write(b);
                zeros = b == 0 ? zeros + 1 : 0;
            }
            return o.toByteArray();
        } catch (RuntimeException e) { return nal; }
    }

    private int bit() { int v = (in[pos >> 3] >> (7 - (pos & 7))) & 1; pos++; return v; }
    private void put(int b) { cur = cur << 1 | b; if (++n == 8) { out.write(cur); cur = n = 0; } }
    private int copy(int bits) { int v = 0; while (bits-- > 0) { int b = bit(); put(b); v = v << 1 | b; } return v; }
    private int ue() {
        int z = 0;
        while (copy(1) == 0) if (++z > 31) throw new IllegalStateException();
        return (1 << z) - 1 + copy(z);
    }
    private void putUe(int v) {
        int len = 32 - Integer.numberOfLeadingZeros(v + 1);
        for (int i = 1; i < len; i++) put(0);
        for (int i = len - 1; i >= 0; i--) put((v + 1) >> i & 1);
    }

    private void hrd() {
        int c = ue() + 1;
        copy(8);
        for (int i = 0; i < c; i++) { ue(); ue(); copy(1); }
        copy(20);
    }

    private byte[] rewrite() {
        copy(8);
        int profile = copy(8);
        copy(16);
        ue();
        if (profile == 100 || profile == 110 || profile == 122 || profile == 244) {
            if (ue() == 3) copy(1);
            ue(); ue(); copy(1);
            if (copy(1) == 1) return null;
        } else if (profile != 66 && profile != 77 && profile != 88) return null;
        ue();
        int poc = ue();
        if (poc == 0) ue();
        else if (poc == 1) { copy(1); ue(); ue(); for (int c = ue(); c > 0; c--) ue(); }
        int refs = ue();
        copy(1); ue(); ue();
        if (copy(1) == 0) copy(1);
        copy(1);
        if (copy(1) == 1) { ue(); ue(); ue(); ue(); }
        if (bit() == 0) { put(1); for (int i = 0; i < 8; i++) put(0); }
        else {
            put(1);
            if (copy(1) == 1 && copy(8) == 255) copy(32);
            if (copy(1) == 1) copy(1);
            if (copy(1) == 1) { copy(4); if (copy(1) == 1) copy(24); }
            if (copy(1) == 1) { ue(); ue(); }
            if (copy(1) == 1) copy(65);
            int a = copy(1);
            if (a == 1) hrd();
            int b = copy(1);
            if (b == 1) hrd();
            if (a + b > 0) copy(1);
            copy(1);
        }
        put(1); put(1);                       // bitstream_restriction_flag, vetores além da borda
        putUe(0); putUe(0); putUe(16); putUe(16);
        putUe(0);                             // quadros fora de ordem: nenhum
        putUe(Math.max(1, refs));
        put(1);
        while (n != 0) put(0);
        return out.toByteArray();
    }
}
