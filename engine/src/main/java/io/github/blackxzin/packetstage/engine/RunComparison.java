package io.github.blackxzin.packetstage.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Comparação lado a lado de duas execuções.
 *
 * @param firstDivergence {@code null} se as linhas do tempo forem idênticas
 */
public record RunComparison(Side left, Side right, Divergence firstDivergence) {

    /** Métricas de uma execução. */
    public record Side(String label, long totalTimeMs, Long dnsWaitMs, Long dnsResolvedAtMs, Long httpResponseAtMs,
                       RequestOutcome outcome, Integer httpStatus, String resultDescription) {

        static Side of(Run run) {
            RunResult r = run.result();
            return new Side(run.label(), r.totalTimeMs(), r.dnsWaitMs(), r.dnsResolvedAtMs(), r.httpResponseAtMs(),
                    r.outcome(), r.httpStatus(), r.summary());
        }
    }

    /**
     * Primeiro índice em que as linhas do tempo diferem (tempo, tipo, origem, destino ou descrição).
     * Um dos eventos é {@code null} quando uma linha do tempo acaba antes da outra.
     */
    public record Divergence(int index, TimelineEvent left, TimelineEvent right, String description) {
    }

    public static RunComparison compare(Run left, Run right) {
        return new RunComparison(Side.of(left), Side.of(right), findDivergence(left, right));
    }

    private static Divergence findDivergence(Run a, Run b) {
        List<TimelineEvent> x = a.timeline().events();
        List<TimelineEvent> y = b.timeline().events();
        int n = Math.max(x.size(), y.size());
        for (int i = 0; i < n; i++) {
            TimelineEvent l = i < x.size() ? x.get(i) : null;
            TimelineEvent r = i < y.size() ? y.get(i) : null;
            if (l == null || r == null || !l.sameOccurrenceAs(r)) {
                return new Divergence(i, l, r, "Evento #" + i + ": " + describe(a.label(), l) + " × "
                        + describe(b.label(), r));
            }
        }
        return null;
    }

    private static String describe(String label, TimelineEvent e) {
        return e == null ? label + " já terminou" : label + " em " + e.timeMs() + " ms — " + e.type().label();
    }

    /** Linhas prontas para exibir, em português. */
    public List<String> summaryLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Tempo total: " + left.label() + " " + left.totalTimeMs() + " ms × " + right.label() + " "
                + right.totalTimeMs() + " ms");
        lines.add("Espera DNS: " + ms(left.dnsWaitMs()) + " × " + ms(right.dnsWaitMs()));
        lines.add("Primeiro evento divergente: " + (firstDivergence == null ? "nenhum (execuções idênticas)"
                : firstDivergence.description()));
        lines.add("Resultado final: " + left.outcome().label() + " × " + right.outcome().label());
        return List.copyOf(lines);
    }

    private static String ms(Long v) {
        return v == null ? "não resolveu" : v + " ms";
    }
}
