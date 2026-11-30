package io.github.blackxzin.packetstage.engine;

/**
 * Métricas da requisição. Campos {@code Long}/{@code Integer} são {@code null} quando o fato não aconteceu.
 *
 * @param dnsQueryStartedAtMs envio da primeira consulta DNS
 * @param dnsResolvedAtMs     instante em que o cliente aceitou a resposta DNS
 * @param resolvedById        resolvedor cuja resposta foi aceita
 * @param httpResponseAtMs    chegada da resposta HTTP ao cliente
 * @param totalTimeMs         conclusão (sucesso/falha) ou último evento, se não concluiu
 * @param summary             frase em português
 */
public record RunResult(RequestOutcome outcome, Integer httpStatus, Long dnsQueryStartedAtMs, Long dnsResolvedAtMs,
                        String resolvedById, Long httpResponseAtMs, long totalTimeMs, String summary) {

    /** Espera pela resolução DNS = aceitação − envio da primeira consulta; {@code null} se não resolveu. */
    public Long dnsWaitMs() {
        if (dnsResolvedAtMs == null || dnsQueryStartedAtMs == null) {
            return null;
        }
        return dnsResolvedAtMs - dnsQueryStartedAtMs;
    }
}
