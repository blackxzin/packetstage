package io.github.blackxzin.packetstage.engine;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.PRIMARY_DNS;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.SECONDARY_DNS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** BR-01..BR-09, BR-11 e demo (DEMO-02, DEMO-05, DEMO-07) no nível do engine. */
class QaBranchTest {

    private final Scenario demo = QaFixtures.demo();

    @Test
    @DisplayName("BR-01: replay até k é prefixo exato da execução completa")
    void replayIsPrefix() {
        Timeline full = QaFixtures.run(demo);
        for (int k = -1; k < full.size(); k++) {
            Simulation sim = new Simulation(demo);
            assertEquals(full.upTo(k), sim.runUntil(k), "k=" + k);
            assertEquals(k, sim.lastEventIndex());
        }
    }

    @Test
    @DisplayName("BR-02: replay até o 1º de dois eventos no mesmo ms não aplica o 2º")
    void replaySameMillisecondByIndex() {
        Timeline full = QaFixtures.run(demo);
        // eventos 0 (início) e 1 (envio da consulta) ocorrem em 0 ms
        assertEquals(full.get(0).timeMs(), full.get(1).timeMs());
        Simulation sim = new Simulation(demo);
        sim.runUntil(0);
        assertEquals(1, sim.timeline().size());
        assertTrue(sim.state().inTransit().isEmpty());
        sim.runUntil(1);
        assertEquals(1, sim.state().inTransit().size());
    }

    @Test
    @DisplayName("BR-03: estado inicial antes do primeiro evento")
    void initialState() {
        Simulation sim = new Simulation(demo);
        SimulationState st = sim.state();
        assertEquals(-1, st.lastEventIndex());
        assertEquals(0L, st.timeMs());
        assertTrue(st.inTransit().isEmpty());
        assertNull(st.pendingDnsQuery());
        assertEquals(RequestOutcome.NOT_STARTED, st.result().outcome());
        assertTrue(sim.timeline().isEmpty());
    }

    @Test
    @DisplayName("BR-04/05 (demo): ramificação em 'DNS Principal recebeu a consulta' com 500 ms → 540/580")
    void demoBranch() {
        Timeline original = QaFixtures.run(demo);
        int idx = QaFixtures.primaryReceivedQueryIndex(original);
        assertEquals(20L, original.get(idx).timeMs());

        Simulation sim = new Simulation(demo);
        sim.runUntil(idx);
        BranchChange change = sim.changeDnsTimeout(500);
        assertEquals(idx, change.afterEventIndex());
        assertEquals(20L, change.atTimeMs());
        assertEquals(500L, change.newExpiryMs());
        Timeline branch = sim.runToEnd();
        RunResult r = sim.result();

        assertEquals(540L, r.dnsResolvedAtMs());
        assertEquals(540L, r.dnsWaitMs());
        assertEquals(580L, r.httpResponseAtMs());
        assertEquals(580L, r.totalTimeMs());
        assertEquals(SECONDARY_DNS, r.resolvedById());
        assertEquals(RequestOutcome.SUCCESS, r.outcome());
        // BR-05: timeout anterior invalidado
        assertEquals(1, branch.count(EventType.TIMEOUT_EXPIRED));
        assertEquals(500L, branch.first(EventType.TIMEOUT_EXPIRED).orElseThrow().timeMs());
        assertTrue(branch.events().stream().noneMatch(e -> e.timeMs() == 3000), "evento em 3000 ms na ramificação");
        assertEquals(1, QaFixtures.countMessages(branch, MessageKind.HTTP_REQUEST));
        // prefixo igual ao original
        assertEquals(original.upTo(idx), branch.upTo(idx));
        // primeiro evento divergente = primeiro após o ponto
        assertTrue(!branch.get(idx + 1).sameOccurrenceAs(original.get(idx + 1)));
    }

    @Test
    @DisplayName("BR-06: prazo já vencido expira no instante da ramificação (10 ms em t=20 → 20/60/100)")
    void expiredDeadline() {
        int idx = QaFixtures.primaryReceivedQueryIndex(QaFixtures.run(demo));
        Simulation sim = new Simulation(demo);
        sim.runUntil(idx);
        BranchChange change = sim.changeDnsTimeout(10);
        assertEquals(20L, change.newExpiryMs());
        Timeline t = sim.runToEnd();

        TimelineEvent timeout = t.first(EventType.TIMEOUT_EXPIRED).orElseThrow();
        assertEquals(20L, timeout.timeMs());
        assertTrue(timeout.index() > idx, "expiração agendada antes do ponto da ramificação");
        assertEquals(20L, t.first(EventType.SECONDARY_QUERY_STARTED).orElseThrow().timeMs());
        assertEquals(60L, sim.result().dnsResolvedAtMs());
        assertEquals(100L, sim.result().httpResponseAtMs());
    }

    @Test
    @DisplayName("BR-07: prazo exatamente no instante da ramificação")
    void deadlineEqualsBranchTime() {
        int idx = QaFixtures.primaryReceivedQueryIndex(QaFixtures.run(demo));
        Simulation sim = QaFixtures.branch(demo, idx, 20);
        TimelineEvent timeout = sim.timeline().first(EventType.TIMEOUT_EXPIRED).orElseThrow();
        assertEquals(20L, timeout.timeMs());
        assertTrue(timeout.index() > idx);
        assertEquals(60L, sim.result().dnsResolvedAtMs());
    }

    @Test
    @DisplayName("BR-08: execução original preservada após rodar a ramificação")
    void originalPreserved() {
        Simulation original = new Simulation(demo);
        Timeline before = original.runToEnd();
        RunResult beforeResult = original.result();

        int idx = QaFixtures.primaryReceivedQueryIndex(before);
        Simulation branch = QaFixtures.branch(original.scenario(), idx, 500);

        assertEquals(before, original.timeline());
        assertEquals(beforeResult, original.result());
        assertEquals(3040L, original.result().dnsResolvedAtMs());
        assertEquals(3080L, original.result().httpResponseAtMs());
        assertEquals(3000L, original.scenario().request().dnsTimeoutMs());
        assertEquals(580L, branch.result().httpResponseAtMs());
        assertEquals(before, QaFixtures.run(demo));
    }

    @Test
    @DisplayName("BR-09: ramificar após DNS resolvido é recusado com mensagem clara")
    void branchAfterResolution() {
        Timeline t = QaFixtures.run(demo);
        int resolved = t.indexOf(e -> e.type() == EventType.DNS_RESPONSE).orElseThrow();
        Simulation sim = new Simulation(demo);
        sim.runUntil(resolved);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> sim.changeDnsTimeout(500));
        assertTrue(ex.getMessage().contains("já terminou"), ex.getMessage());
    }

    @Test
    @DisplayName("Prazo inválido na ramificação é recusado")
    void invalidBranchTimeout() {
        Simulation sim = new Simulation(demo);
        sim.runUntil(2);
        assertThrows(IllegalArgumentException.class, () -> sim.changeDnsTimeout(0));
        assertThrows(IllegalArgumentException.class, () -> sim.changeDnsTimeout(-5));
        assertThrows(IllegalArgumentException.class, () -> sim.changeDnsTimeout(ScenarioValidator.MAX_TIME_MS + 1));
        // nada mudou após as recusas
        assertEquals(3000L, sim.state().pendingDnsQuery().expiresAtMs());
    }

    @Test
    @DisplayName("Ramificação no estado inicial: prazo vale para as próximas consultas")
    void branchAtInitialState() {
        Simulation sim = new Simulation(demo);
        BranchChange c = sim.changeDnsTimeout(500);
        assertEquals(-1, c.afterEventIndex());
        assertNull(c.newExpiryMs());
        sim.runToEnd();
        assertEquals(540L, sim.result().dnsResolvedAtMs());
        assertEquals(580L, sim.result().httpResponseAtMs());
    }

    @Test
    @DisplayName("Mudar o prazo duas vezes no mesmo ponto: só o último vale")
    void branchTwice() {
        Simulation sim = new Simulation(demo);
        sim.runUntil(2);
        sim.changeDnsTimeout(100);
        sim.changeDnsTimeout(500);
        Timeline t = sim.runToEnd();
        assertEquals(1, t.count(EventType.TIMEOUT_EXPIRED));
        assertEquals(580L, sim.result().httpResponseAtMs());
    }

    @Test
    @DisplayName("Ramificar durante a consulta ao secundário altera o prazo dela")
    void branchDuringSecondary() {
        Scenario s = QaFixtures.withNode(demo, SECONDARY_DNS, n -> n.withAvailable(false));
        Timeline orig = QaFixtures.run(s);
        int secArrived = orig.indexOf(e -> e.type() == EventType.MESSAGE_ARRIVED
                && SECONDARY_DNS.equals(e.destinationId())).orElseThrow();
        Simulation sim = new Simulation(s);
        sim.runUntil(secArrived);
        assertEquals(SECONDARY_DNS, sim.state().pendingDnsQuery().resolverId());
        BranchChange c = sim.changeDnsTimeout(100);
        assertEquals(3100L, c.newExpiryMs());
        sim.runToEnd();
        assertEquals(RequestOutcome.DNS_FAILED, sim.result().outcome());
        assertEquals(3100L, sim.result().totalTimeMs());
    }

    @Test
    @DisplayName("BR-11: ramificação de ramificação mantém as anteriores intactas")
    void branchOfBranch() {
        Timeline original = QaFixtures.run(demo);
        int idx = QaFixtures.primaryReceivedQueryIndex(original);
        Simulation b1 = QaFixtures.branch(demo, idx, 500);
        Timeline b1Timeline = b1.timeline();

        // ramificação da b1: reexecuta b1 até o mesmo ponto e aplica 1000 ms
        Simulation b2 = new Simulation(demo);
        b2.runUntil(idx);
        b2.changeDnsTimeout(500);
        b2.changeDnsTimeout(1000);
        b2.runToEnd();

        assertEquals(1080L, b2.result().httpResponseAtMs());
        assertEquals(b1Timeline, b1.timeline());
        assertEquals(original, QaFixtures.run(demo));
    }

    @Test
    @DisplayName("GEN-05: withX devolve cópia e não altera o original")
    void immutability() {
        Topology t = demo.topology();
        Node primary = t.requireNode(PRIMARY_DNS);
        Topology changed = t.withNode(primary.withAvailable(true));
        assertEquals(false, t.requireNode(PRIMARY_DNS).available());
        assertEquals(true, changed.requireNode(PRIMARY_DNS).available());
        assertThrows(UnsupportedOperationException.class, () -> t.nodes().add(primary));
        assertThrows(UnsupportedOperationException.class,
                () -> QaFixtures.run(demo).events().clear());
    }
}
