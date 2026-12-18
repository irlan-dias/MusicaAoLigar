package br.com.identidadeoffroad.gopro;

/** Decide a hora de mostrar cada quadro, para compensar as rajadas do Wi-Fi com a menor espera possível. Java puro. */
final class Ritmo {
    static final long MIN = 25_000_000L, MAX = 160_000_000L, QUEBRA = 700_000_000L;
    private long offset, delay = 60_000_000L, lastPts = -1, lastShow;
    private boolean started;

    /** Recebe o relógio do quadro (µs) e a hora atual (ns); devolve a hora de mostrar (ns). */
    long show(long ptsUs, long now) {
        long arrival = now - ptsUs * 1000;
        if (!started || ptsUs <= lastPts || Math.abs(arrival - offset) > QUEBRA) {
            started = true;
            offset = arrival;
        }
        lastPts = ptsUs;
        // O menor atraso visto é a referência; sobe devagar para acompanhar a diferença entre os relógios.
        offset = Math.min(arrival, offset + 30_000);
        long late = arrival - offset;
        delay = Math.max(MIN, Math.max(delay - 150_000, Math.min(MAX, late + 8_000_000)));
        long t = Math.max(now, ptsUs * 1000 + offset + delay);
        if (t <= lastShow && lastShow - t < QUEBRA) t = lastShow + 1_000_000;
        return lastShow = t;
    }

    long delayMs() { return delay / 1_000_000; }
}
