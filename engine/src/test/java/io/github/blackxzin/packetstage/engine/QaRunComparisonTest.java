package io.github.blackxzin.packetstage.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Run, BranchService e RunComparison: BR-04, BR-08, BR-10, BR-11, DEMO-02..07. */
class QaRunComparisonTest {

    private final BranchService service = new BranchService();
    private final Run original = Run.original(QaFixtures.demo());
    private final int idx = QaFixtures.primaryReceivedQueryIndex(original.timeline());

    @Test
    @DisplayName("DEMO: original 3040/3080, ramificação 540/580, comparação lado a lado")
    void demoComparison() {
        Timeline originalBefore = original.timeline();
        Run branch = service.branchWithDnsTimeout(original, idx, 500);

        assertTrue(branch.isBranch());
        assertTrue(!original.isBranch());
        assertSame(originalBefore, original.timeline());

        RunComparison c = RunComparison.compare(original, branch);
        assertEquals(3080L, c.left().totalTimeMs());
        assertEquals(580L, c.right().totalTimeMs());
        assertEquals(3040L, c.left().dnsWaitMs());
        assertEquals(540L, c.right().dnsWaitMs());
        assertEquals(3040L, c.left().dnsResolvedAtMs());
        assertEquals(540L, c.right().dnsResolvedAtMs());
        assertEquals(3080L, c.left().httpResponseAtMs());
        assertEquals(580L, c.right().httpResponseAtMs());
        assertEquals(RequestOutcome.SUCCESS, c.left().outcome());
        assertEquals(RequestOutcome.SUCCESS, c.right().outcome());
        assertEquals(200, c.right().httpStatus());

        RunComparison.Divergence d = c.firstDivergence();
        assertEquals(idx + 1, d.index());
        assertEquals(3000L, d.left().timeMs());
        assertEquals(EventType.TIMEOUT_EXPIRED, d.left().type());
        assertEquals(500L, d.right().timeMs());
        assertEquals(EventType.TIMEOUT_EXPIRED, d.right().type());

        List<String> lines = c.summaryLines();
        assertEquals(4, lines.size());
        assertTrue(lines.get(0).contains("3080") && lines.get(0).contains("580"), lines.get(0));
        assertTrue(lines.get(1).contains("3040") && lines.get(1).contains("540"), lines.get(1));

        // DEMO-07: original disponível e intacta depois de rodar a ramificação
        assertEquals(Run.original(QaFixtures.demo()), original);
    }

    @Test
    @DisplayName("Comparar execuções idênticas: sem divergência")
    void identical() {
        RunComparison c = RunComparison.compare(original, Run.original(QaFixtures.demo()));
        assertNull(c.firstDivergence());
        assertTrue(c.summaryLines().get(2).contains("nenhum"));
    }

    @Test
    @DisplayName("Divergência quando uma linha do tempo é prefixo da outra")
    void prefixDivergence() {
        Run truncated = new Run("Cortada", original.scenario(), List.of(), original.timeline().upTo(idx),
                original.result());
        RunComparison.Divergence d = RunComparison.compare(original, truncated).firstDivergence();
        assertEquals(idx + 1, d.index());
        assertNull(d.right());
        assertTrue(d.description().contains("já terminou"), d.description());
    }

    @Test
    @DisplayName("Comparação com falha DNS mostra 'não resolveu'")
    void comparisonWithFailure() {
        Scenario down = QaFixtures.withNode(QaFixtures.demo(), SampleScenarios.SECONDARY_DNS,
                n -> n.withAvailable(false));
        RunComparison c = RunComparison.compare(original, Run.original(down));
        assertTrue(c.summaryLines().get(1).contains("não resolveu"), c.summaryLines().get(1));
        assertEquals(RequestOutcome.DNS_FAILED, c.right().outcome());
    }

    @Test
    @DisplayName("Replay de ramificação reaplica a alteração e reproduz a mesma linha do tempo")
    void replayBranch() {
        Run branch = service.branchWithDnsTimeout(original, idx, 500);
        for (int k = -1; k < branch.timeline().size(); k++) {
            assertEquals(branch.timeline().upTo(k), branch.replayTo(k).timeline(), "k=" + k);
        }
        assertEquals(500L, branch.stateAt(idx).pendingDnsQuery().expiresAtMs());
        assertEquals(3000L, original.stateAt(idx).pendingDnsQuery().expiresAtMs());
    }

    @Test
    @DisplayName("BR-11: ramificação de ramificação em ponto anterior descarta a alteração posterior")
    void branchOfBranch() {
        Run b1 = service.branchWithDnsTimeout(original, idx, 500);
        Run b2 = service.branchWithDnsTimeout(b1, idx, 1000);
        assertEquals(1080L, b2.result().httpResponseAtMs());
        assertEquals(2, b2.changes().size());
        Run b3 = service.branchWithDnsTimeout(b1, 1, 200);
        assertEquals(1, b3.changes().size());
        assertEquals(280L, b3.result().httpResponseAtMs());
        assertEquals(580L, b1.result().httpResponseAtMs());
        assertEquals(3080L, original.result().httpResponseAtMs());
    }

    @Test
    @DisplayName("BR-06 via serviço: prazo vencido")
    void expiredViaService() {
        Run b = service.branchWithDnsTimeout(original, idx, 10);
        assertEquals(20L, b.changes().get(0).newExpiryMs());
        assertEquals(100L, b.result().httpResponseAtMs());
    }

    @Test
    @DisplayName("Índice fora da linha do tempo e ramificação após DNS resolvido são recusados")
    void invalidBranches() {
        assertThrows(IllegalArgumentException.class, () -> service.branchWithDnsTimeout(original, -2, 500));
        assertThrows(IllegalArgumentException.class,
                () -> service.branchWithDnsTimeout(original, original.timeline().size(), 500));
        int resolved = original.timeline().indexOf(e -> e.type() == EventType.DNS_RESPONSE).orElseThrow();
        assertThrows(IllegalStateException.class, () -> service.branchWithDnsTimeout(original, resolved, 500));
    }

    @Test
    @DisplayName("Rótulo automático e estado por tempo")
    void labelsAndStateAtTime() {
        Run b = service.branchWithDnsTimeout(original, idx, 500);
        assertTrue(b.label().contains("500") && b.label().contains("#" + idx), b.label());
        assertTrue(service.branchWithDnsTimeout(original, -1, 500).label().contains("estado inicial"));
        assertEquals(3080L, original.endTimeMs());
        SimulationState st = original.stateAtTime(1000);
        assertTrue(st.waitingReason().contains("DNS Principal"), st.waitingReason());
        assertEquals(-1, original.stateAtTime(-1).lastEventIndex());
        assertEquals(1, original.inTransitAt(10).size());
    }
}
