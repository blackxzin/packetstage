package io.github.blackxzin.packetstage.engine;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.CLIENT;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.PRIMARY_DNS;

final class Fixtures {

    private Fixtures() {
    }

    static Scenario demo() {
        return SampleScenarios.dnsFallback();
    }

    static Scenario withNode(Scenario s, String id, java.util.function.UnaryOperator<Node> change) {
        Topology t = s.topology();
        return s.withTopology(t.withNode(change.apply(t.requireNode(id))));
    }

    static Scenario primaryAvailable() {
        return withNode(demo(), PRIMARY_DNS, n -> n.withAvailable(true));
    }

    static Scenario withTimeout(Scenario s, long timeoutMs) {
        return s.withRequest(s.request().withDnsTimeoutMs(timeoutMs));
    }

    /** Índice do evento em que o DNS Principal recebe a consulta. */
    static int primaryReceivedIndex(Run run) {
        return run.timeline().indexOf(e -> e.type() == EventType.MESSAGE_ARRIVED
                && PRIMARY_DNS.equals(e.destinationId()) && CLIENT.equals(e.originId())).orElseThrow();
    }

    static long countHttpRequests(Timeline t) {
        return t.messages().stream().filter(m -> m.kind() == MessageKind.HTTP_REQUEST).count();
    }
}
