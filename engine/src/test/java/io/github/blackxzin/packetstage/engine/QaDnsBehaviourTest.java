package io.github.blackxzin.packetstage.engine;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.API;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.CLIENT;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.PRIMARY_DNS;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.SECONDARY_DNS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ENG-10..18. */
class QaDnsBehaviourTest {

    @Test
    @DisplayName("ENG-10/11: DNS responde antes do timeout; timeout antigo não gera fallback")
    void dnsAnswersBeforeTimeout() {
        Simulation sim = new Simulation(QaFixtures.primaryAvailable(QaFixtures.demo()));
        Timeline t = sim.runToEnd();
        RunResult r = sim.result();

        assertEquals(RequestOutcome.SUCCESS, r.outcome());
        assertEquals(40L, r.dnsResolvedAtMs());
        assertEquals(PRIMARY_DNS, r.resolvedById());
        assertEquals(80L, r.httpResponseAtMs());
        assertEquals(80L, r.totalTimeMs());
        assertEquals(0, t.count(EventType.SECONDARY_QUERY_STARTED));
        assertEquals(0, t.count(EventType.TIMEOUT_EXPIRED));
        assertEquals(1, QaFixtures.countMessages(t, MessageKind.HTTP_REQUEST));
        assertEquals(1, QaFixtures.countMessages(t, MessageKind.DNS_QUERY));
        assertTrue(t.last().orElseThrow().timeMs() <= 80, "timeout de 3000 ms ficou na fila");
    }

    @Test
    @DisplayName("ENG-12: fallback — 3040 ms DNS, 3080 ms HTTP")
    void fallback() {
        Simulation sim = new Simulation(QaFixtures.demo());
        Timeline t = sim.runToEnd();
        RunResult r = sim.result();

        assertEquals(RequestOutcome.SUCCESS, r.outcome());
        assertEquals(200, r.httpStatus());
        assertEquals(0L, r.dnsQueryStartedAtMs());
        assertEquals(3040L, r.dnsResolvedAtMs());
        assertEquals(3040L, r.dnsWaitMs());
        assertEquals(SECONDARY_DNS, r.resolvedById());
        assertEquals(3080L, r.httpResponseAtMs());
        assertEquals(3080L, r.totalTimeMs());

        assertEquals(3000L, t.first(EventType.TIMEOUT_EXPIRED).orElseThrow().timeMs());
        assertEquals(3000L, t.first(EventType.SECONDARY_QUERY_STARTED).orElseThrow().timeMs());
        assertEquals(1, t.count(EventType.SECONDARY_QUERY_STARTED));
        assertEquals(1, QaFixtures.countMessages(t, MessageKind.HTTP_REQUEST));
    }

    @Test
    @DisplayName("ENG-14: resolvedor indisponível recebe e não responde")
    void unavailableResolverReceivesButSilent() {
        Timeline t = QaFixtures.run(QaFixtures.demo());
        int idx = QaFixtures.primaryReceivedQueryIndex(t);
        assertEquals(20L, t.get(idx).timeMs());
        assertTrue(t.messages().stream().noneMatch(m -> PRIMARY_DNS.equals(m.fromId())),
                "DNS Principal indisponível enviou mensagem");
    }

    @Test
    @DisplayName("ENG-13: resposta tardia (após aceitação) é ignorada e não gera 2ª HTTP")
    void lateResponseAfterAcceptance() {
        Scenario s = QaFixtures.timeout(QaFixtures.withNode(QaFixtures.demo(), PRIMARY_DNS,
                n -> n.withAvailable(true).withResponseDelayMs(2000)), 500);
        Simulation sim = new Simulation(s);
        Timeline t = sim.runToEnd();

        assertEquals(540L, sim.result().dnsResolvedAtMs());
        assertEquals(SECONDARY_DNS, sim.result().resolvedById());
        assertEquals(580L, sim.result().httpResponseAtMs());
        TimelineEvent late = t.first(EventType.LATE_RESPONSE_IGNORED).orElseThrow();
        assertEquals(2040L, late.timeMs());
        assertEquals(PRIMARY_DNS, late.originId());
        assertEquals(1, t.count(EventType.DNS_RESPONSE));
        assertEquals(1, QaFixtures.countMessages(t, MessageKind.HTTP_REQUEST));
        assertEquals(1, t.count(EventType.HTTP_RESPONSE));
    }

    @Test
    @DisplayName("ENG-13 borda: resposta do primário expirado chega no mesmo ms do secundário")
    void lateResponseSameMillisecondAsSecondary() {
        Scenario s = QaFixtures.timeout(QaFixtures.withNode(QaFixtures.demo(), PRIMARY_DNS,
                n -> n.withAvailable(true).withResponseDelayMs(500)), 500);
        Simulation sim = new Simulation(s);
        Timeline t = sim.runToEnd();

        assertEquals(540L, sim.result().dnsResolvedAtMs());
        assertEquals(SECONDARY_DNS, sim.result().resolvedById());
        assertEquals(1, t.count(EventType.DNS_RESPONSE));
        assertEquals(1, QaFixtures.countMessages(t, MessageKind.HTTP_REQUEST));
        assertEquals(580L, sim.result().totalTimeMs());
        // determinístico: mesmo resultado em nova execução
        assertEquals(t, QaFixtures.run(s));
    }

    @Test
    @DisplayName("ENG-16: ambos resolvedores indisponíveis → falha DNS sem HTTP")
    void bothResolversDown() {
        Scenario s = QaFixtures.withNode(QaFixtures.demo(), SECONDARY_DNS, n -> n.withAvailable(false));
        Simulation sim = new Simulation(s);
        Timeline t = sim.runToEnd();

        assertEquals(RequestOutcome.DNS_FAILED, sim.result().outcome());
        assertNull(sim.result().httpStatus());
        assertNull(sim.result().dnsWaitMs());
        assertEquals(6000L, sim.result().totalTimeMs());
        assertEquals(0, QaFixtures.countMessages(t, MessageKind.HTTP_REQUEST));
        assertEquals(1, t.count(EventType.REQUEST_FAILED));
        assertTrue(sim.isFinished());
    }

    @Test
    @DisplayName("Sem secundário: timeout do primário encerra com falha")
    void noSecondary() {
        Scenario s = QaFixtures.demo().withRequest(QaFixtures.demo().request().withSecondaryResolverId(null));
        Simulation sim = new Simulation(s);
        sim.runToEnd();
        assertEquals(RequestOutcome.DNS_FAILED, sim.result().outcome());
        assertEquals(3000L, sim.result().totalTimeMs());
    }

    @Test
    @DisplayName("API indisponível → NO_RESPONSE")
    void apiDown() {
        Simulation sim = new Simulation(QaFixtures.withNode(QaFixtures.demo(), API, n -> n.withAvailable(false)));
        sim.runToEnd();
        assertEquals(RequestOutcome.NO_RESPONSE, sim.result().outcome());
        assertEquals(3040L, sim.result().dnsResolvedAtMs());
        assertNull(sim.result().httpResponseAtMs());
    }

    @Test
    @DisplayName("Link ausente no sentido de ida → mensagem descartada e fallback")
    void missingLinkDropsMessage() {
        Scenario base = QaFixtures.primaryAvailable(QaFixtures.demo());
        Scenario s = base.withTopology(base.topology().withoutLink(CLIENT, PRIMARY_DNS));
        Simulation sim = new Simulation(s);
        Timeline t = sim.runToEnd();
        assertEquals(1, t.count(EventType.MESSAGE_DROPPED));
        assertEquals(3040L, sim.result().dnsResolvedAtMs());
    }

    @Test
    @DisplayName("ENG-17: motivo da espera durante a espera pelo DNS Principal")
    void waitingReason() {
        Simulation sim = new Simulation(QaFixtures.demo());
        sim.runUntilTime(1000);
        SimulationState st = sim.state();
        String reason = st.waitingReason();
        assertTrue(reason.contains("DNS Principal"), reason);
        assertTrue(reason.contains("3000"), reason);
        PendingDnsQuery p = st.pendingDnsQuery();
        assertEquals(PRIMARY_DNS, p.resolverId());
        assertEquals(0L, p.sentAtMs());
        assertEquals(3000L, p.expiresAtMs());
        assertFalse(p.secondary());
    }

    @Test
    @DisplayName("ENG-18: mensagem em trânsito Cliente → DNS Principal no instante 10")
    void inTransit() {
        Timeline t = QaFixtures.run(QaFixtures.demo());
        List<MessageInfo> m = t.inTransitAt(10);
        assertEquals(1, m.size());
        assertEquals(CLIENT, m.get(0).fromId());
        assertEquals(PRIMARY_DNS, m.get(0).toId());
        assertEquals(0L, m.get(0).sentAtMs());
        assertEquals(20L, m.get(0).arrivesAtMs());
        assertEquals(0.5, m.get(0).progressAt(10), 1e-9);
        assertTrue(t.inTransitAt(1000).isEmpty());
    }

    @Test
    @DisplayName("inTransitAfter distingue eventos no mesmo ms pelo índice")
    void inTransitAfterIndex() {
        Timeline t = QaFixtures.run(QaFixtures.demo());
        int sent = t.indexOf(e -> e.type() == EventType.MESSAGE_SENT).orElseThrow();
        assertTrue(t.inTransitAfter(sent - 1).isEmpty());
        assertEquals(1, t.inTransitAfter(sent).size());
        assertTrue(t.inTransitAfter(t.size() - 1).isEmpty());
    }

    @Test
    @DisplayName("Cenário inválido é rejeitado pelo construtor da simulação")
    void invalidScenarioRejected() {
        Scenario bad = QaFixtures.timeout(QaFixtures.demo(), -1);
        InvalidScenarioException ex = assertThrows(InvalidScenarioException.class, () -> new Simulation(bad));
        assertTrue(ex.getMessage().contains("request.dnsTimeoutMs"), ex.getMessage());
    }
}
