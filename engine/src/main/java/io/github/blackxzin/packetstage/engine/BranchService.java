package io.github.blackxzin.packetstage.engine;

import java.util.ArrayList;
import java.util.List;

/** Cria ramificações sem tocar na execução de origem (que é imutável). */
public final class BranchService {

    /**
     * Reexecuta {@code base} até o evento {@code eventIndex}, muda o prazo DNS para {@code newDnsTimeoutMs}
     * e roda até o fim. Novo vencimento da consulta pendente = envio + novo prazo; se já passou, expira no
     * instante da ramificação; o timeout anterior é invalidado.
     *
     * @param eventIndex -1 = a partir do estado inicial
     * @throws IllegalArgumentException índice ou prazo inválido
     * @throws IllegalStateException    não há consulta DNS pendente (resolução já terminou nesse ponto)
     */
    public Run branchWithDnsTimeout(Run base, int eventIndex, long newDnsTimeoutMs, String label) {
        Simulation sim = base.replayTo(eventIndex);
        BranchChange change = sim.changeDnsTimeout(newDnsTimeoutMs);
        sim.runToEnd();
        List<BranchChange> changes = new ArrayList<>();
        for (BranchChange c : base.changes()) {
            if (c.afterEventIndex() <= eventIndex) {
                changes.add(c);
            }
        }
        changes.add(change);
        return new Run(label, base.scenario(), changes, sim.timeline(), sim.result());
    }

    /** Igual ao anterior com rótulo automático, ex.: "Ramificação (timeout 500 ms no evento #2)". */
    public Run branchWithDnsTimeout(Run base, int eventIndex, long newDnsTimeoutMs) {
        String where = eventIndex < 0 ? "no estado inicial" : "no evento #" + eventIndex;
        return branchWithDnsTimeout(base, eventIndex, newDnsTimeoutMs,
                "Ramificação (timeout " + newDnsTimeoutMs + " ms " + where + ")");
    }
}
