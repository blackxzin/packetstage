package io.github.blackxzin.packetstage.engine;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Execução completa e imutável: cenário + alterações de ramificação + linha do tempo resultante.
 * O replay é feito reexecutando o cenário desde o início ({@link #replayTo(int)}).
 *
 * @param label   nome exibido (ex.: "Original", "Ramificação 1")
 * @param changes alterações aplicadas, em ordem; vazio na execução original
 */
public record Run(String label, Scenario scenario, List<BranchChange> changes, Timeline timeline, RunResult result) {

    public Run {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(scenario, "scenario");
        changes = List.copyOf(changes);
        Objects.requireNonNull(timeline, "timeline");
        Objects.requireNonNull(result, "result");
    }

    /** Roda o cenário até o fim e devolve a execução original. */
    public static Run original(Scenario scenario) {
        Simulation sim = new Simulation(scenario);
        sim.runToEnd();
        return new Run("Original", scenario, List.of(), sim.timeline(), sim.result());
    }

    public boolean isBranch() {
        return !changes.isEmpty();
    }

    /**
     * Nova simulação reexecutada desde o início até o evento {@code eventIndex} (inclusive),
     * reaplicando as alterações de ramificação com {@code afterEventIndex <= eventIndex}.
     * {@code -1} = estado inicial (antes do primeiro evento).
     */
    public Simulation replayTo(int eventIndex) {
        if (eventIndex < -1 || eventIndex >= timeline.size()) {
            throw new IllegalArgumentException("Índice de evento fora da linha do tempo: " + eventIndex
                    + " (válidos: -1 a " + (timeline.size() - 1) + ").");
        }
        Simulation sim = new Simulation(scenario);
        List<BranchChange> ordered = changes.stream()
                .sorted(Comparator.comparingInt(BranchChange::afterEventIndex)).toList();
        for (BranchChange c : ordered) {
            if (c.afterEventIndex() > eventIndex) {
                break;
            }
            sim.runUntil(c.afterEventIndex());
            sim.changeDnsTimeout(c.newDnsTimeoutMs());
        }
        sim.runUntil(eventIndex);
        return sim;
    }

    /** Estado logo após o evento {@code eventIndex} (-1 = estado inicial). */
    public SimulationState stateAt(int eventIndex) {
        return replayTo(eventIndex).state();
    }

    /** Estado no instante virtual {@code timeMs}: todos os eventos com tempo {@code <= timeMs} processados. */
    public SimulationState stateAtTime(long timeMs) {
        int last = -1;
        for (TimelineEvent e : timeline.events()) {
            if (e.timeMs() <= timeMs) {
                last = e.index();
            } else {
                break;
            }
        }
        return stateAt(last);
    }

    /** Mensagens em trânsito no instante virtual {@code timeMs} (para animação). */
    public List<MessageInfo> inTransitAt(long timeMs) {
        return timeline.inTransitAt(timeMs);
    }

    /** Duração da execução no relógio virtual (último evento). */
    public long endTimeMs() {
        return timeline.last().map(TimelineEvent::timeMs).orElse(0L);
    }
}
