package io.github.blackxzin.packetstage.engine;

/**
 * Mensagem atravessando um link, para animação.
 *
 * @param id          único dentro de uma execução
 * @param sentAtMs    instante de envio (relógio virtual)
 * @param arrivesAtMs instante de chegada = envio + latência do link
 * @param summary     texto curto, ex.: "Consulta DNS: api.exemplo.com"
 */
public record MessageInfo(long id, MessageKind kind, String fromId, String toId,
                          long sentAtMs, long arrivesAtMs, String requestId, String summary) {

    /** {@code sentAtMs <= t < arrivesAtMs}. */
    public boolean isInTransitAt(long timeMs) {
        return sentAtMs <= timeMs && timeMs < arrivesAtMs;
    }

    /** Fração do trajeto percorrida no instante {@code t} (0.0 a 1.0), para interpolar a posição na tela. */
    public double progressAt(double timeMs) {
        long duration = arrivesAtMs - sentAtMs;
        if (duration <= 0) {
            return 1.0;
        }
        double p = (timeMs - sentAtMs) / duration;
        return Math.max(0.0, Math.min(1.0, p));
    }
}
