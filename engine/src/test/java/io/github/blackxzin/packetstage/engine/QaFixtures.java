package io.github.blackxzin.packetstage.engine;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.API;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.CLIENT;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.PRIMARY_DNS;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.SECONDARY_DNS;

import java.util.List;

/** Utilidades compartilhadas pelos testes do QA (ver docs/TEST-PLAN.md). */
final class QaFixtures {

    private QaFixtures() {
    }

    static Scenario demo() {
        return SampleScenarios.dnsFallback();
    }

    static Scenario withNode(Scenario s, String id, java.util.function.UnaryOperator<Node> change) {
        Node changed = change.apply(s.topology().requireNode(id));
        return s.withTopology(s.topology().withNode(changed));
    }

    static Scenario primaryAvailable(Scenario s) {
        return withNode(s, PRIMARY_DNS, n -> n.withAvailable(true));
    }

    static Scenario timeout(Scenario s, long ms) {
        return s.withRequest(s.request().withDnsTimeoutMs(ms));
    }

    static Timeline run(Scenario s) {
        return new Simulation(s).runToEnd();
    }

    /** Índice do evento "DNS Principal recebeu a consulta". */
    static int primaryReceivedQueryIndex(Timeline t) {
        return t.indexOf(e -> e.type() == EventType.MESSAGE_ARRIVED
                        && e.message() != null
                        && e.message().kind() == MessageKind.DNS_QUERY
                        && PRIMARY_DNS.equals(e.destinationId()))
                .orElseThrow();
    }

    /** Reexecuta desde o início até o índice, aplica o novo prazo e roda até o fim. */
    static Simulation branch(Scenario s, int afterIndex, long newTimeoutMs) {
        Simulation sim = new Simulation(s);
        sim.runUntil(afterIndex);
        sim.changeDnsTimeout(newTimeoutMs);
        sim.runToEnd();
        return sim;
    }

    static long countMessages(Timeline t, MessageKind kind) {
        return t.messages().stream().filter(m -> m.kind() == kind).count();
    }

    static List<String> ids() {
        return List.of(CLIENT, PRIMARY_DNS, SECONDARY_DNS, API);
    }
}
