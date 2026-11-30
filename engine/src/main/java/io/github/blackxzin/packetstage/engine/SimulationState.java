package io.github.blackxzin.packetstage.engine;

import java.util.List;

/**
 * Fotografia imutável da simulação após o evento {@code lastEventIndex}.
 *
 * @param timeMs          relógio virtual (instante do último evento; 0 no estado inicial)
 * @param lastEventIndex  -1 = estado inicial
 * @param inTransit       mensagens enviadas e ainda não entregues
 * @param pendingDnsQuery consulta DNS aguardando resposta, ou {@code null}
 * @param dnsTimeoutMs    prazo em vigor para novas consultas
 * @param waitingReason   explicação em português do que a requisição está esperando
 */
public record SimulationState(long timeMs, int lastEventIndex, boolean finished, List<MessageInfo> inTransit,
                              PendingDnsQuery pendingDnsQuery, long dnsTimeoutMs, String waitingReason,
                              RunResult result) {

    public SimulationState {
        inTransit = List.copyOf(inTransit);
    }
}
