package io.github.blackxzin.packetstage.engine;

import org.junit.jupiter.api.Test;

import static io.github.blackxzin.packetstage.engine.EventType.*;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.*;
import static org.junit.jupiter.api.Assertions.*;

class BranchTest {

    private final BranchService branches = new BranchService();

    @Test
    void demoBranchWith500msResolvesAt540AndHttpAt580() {
        Run original = Run.original(Fixtures.demo());
        int idx = Fixtures.primaryReceivedIndex(original);
        assertEquals(2, idx);
        Run branch = branches.branchWithDnsTimeout(original, idx, 500);
        assertEquals(540L, branch.result().dnsResolvedAtMs());
        assertEquals(540L, branch.result().dnsWaitMs());
        assertEquals(580L, branch.result().httpResponseAtMs());
        assertEquals(500L, branch.changes().get(0).newExpiryMs());
        assertEquals(20L, branch.changes().get(0).atTimeMs());
        TimelineEvent timeout = branch.timeline().first(TIMEOUT_EXPIRED).orElseThrow();
        assertEquals(500, timeout.timeMs());
        // timeout antigo invalidado: nada em 3000 ms e só uma consulta ao secundário
        assertTrue(branch.timeline().events().stream().noneMatch(e -> e.timeMs() == 3000));
        assertEquals(1, branch.timeline().count(SECONDARY_QUERY_STARTED));
        assertEquals(1, Fixtures.countHttpRequests(branch.timeline()));
    }

    @Test
    void originalRunIsPreserved() {
        Run original = Run.original(Fixtures.demo());
        Timeline before = original.timeline();
        RunResult resultBefore = original.result();
        Run branch = branches.branchWithDnsTimeout(original, 2, 500);
        Run branchOfBranch = branches.branchWithDnsTimeout(branch, 2, 100);
        assertEquals(before, original.timeline());
        assertEquals(resultBefore, original.result());
        assertEquals(3040L, original.result().dnsResolvedAtMs());
        assertEquals(3080L, original.result().httpResponseAtMs());
        assertEquals(Run.original(Fixtures.demo()), original);
        assertEquals(580L, branch.result().httpResponseAtMs());
        assertEquals(180L, branchOfBranch.result().httpResponseAtMs());
        assertFalse(original.isBranch());
    }

    @Test
    void expiredDeadlineFiresAtBranchInstant() {
        Run original = Run.original(Fixtures.demo());
        Run branch = branches.branchWithDnsTimeout(original, 2, 10);
        assertEquals(20L, branch.changes().get(0).newExpiryMs());
        TimelineEvent timeout = branch.timeline().first(TIMEOUT_EXPIRED).orElseThrow();
        assertEquals(20, timeout.timeMs());
        assertEquals(3, timeout.index(), "expira depois do evento selecionado");
        assertEquals(20, branch.timeline().first(SECONDARY_QUERY_STARTED).orElseThrow().timeMs());
        assertEquals(60L, branch.result().dnsResolvedAtMs());
        assertEquals(100L, branch.result().httpResponseAtMs());
    }

    @Test
    void deadlineEqualToBranchInstantFiresAfterSelectedEvent() {
        Run branch = branches.branchWithDnsTimeout(Run.original(Fixtures.demo()), 2, 20);
        TimelineEvent timeout = branch.timeline().first(TIMEOUT_EXPIRED).orElseThrow();
        assertEquals(20, timeout.timeMs());
        assertEquals(3, timeout.index());
        assertEquals(100L, branch.result().httpResponseAtMs());
    }

    @Test
    void branchFromInitialStateAppliesToFutureQueries() {
        Run branch = branches.branchWithDnsTimeout(Run.original(Fixtures.demo()), -1, 500);
        assertNull(branch.changes().get(0).newExpiryMs());
        assertEquals(540L, branch.result().dnsResolvedAtMs());
        assertEquals(580L, branch.result().httpResponseAtMs());
    }

    @Test
    void branchAfterDnsResolvedIsRefused() {
        Run original = Run.original(Fixtures.demo());
        int afterDns = original.timeline().first(DNS_RESPONSE).orElseThrow().index();
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> branches.branchWithDnsTimeout(original, afterDns, 500));
        assertTrue(e.getMessage().contains("Não há consulta DNS pendente"));
        assertEquals(3080L, original.result().httpResponseAtMs());
    }

    @Test
    void invalidBranchArgumentsAreRejected() {
        Run original = Run.original(Fixtures.demo());
        assertThrows(IllegalArgumentException.class, () -> branches.branchWithDnsTimeout(original, 99, 500));
        assertThrows(IllegalArgumentException.class, () -> branches.branchWithDnsTimeout(original, -2, 500));
        assertThrows(IllegalArgumentException.class, () -> branches.branchWithDnsTimeout(original, 2, 0));
    }

    @Test
    void replayStopsAtIndexEvenWithinSameMillisecond() {
        Run original = Run.original(Fixtures.demo());
        // eventos 3, 4 e 5 acontecem em 3000 ms
        Simulation sim = original.replayTo(3);
        assertEquals(original.timeline().upTo(3), sim.timeline());
        assertEquals(TIMEOUT_EXPIRED, sim.timeline().last().orElseThrow().type());
        assertTrue(sim.state().inTransit().isEmpty());
        for (int i = -1; i < original.timeline().size(); i++) {
            assertEquals(original.timeline().upTo(i), original.replayTo(i).timeline());
        }
    }

    @Test
    void branchReplayReproducesBranchTimeline() {
        Run branch = branches.branchWithDnsTimeout(Run.original(Fixtures.demo()), 2, 500);
        int last = branch.timeline().size() - 1;
        assertEquals(branch.timeline(), branch.replayTo(last).timeline());
        assertEquals(500, branch.stateAt(2).pendingDnsQuery().expiresAtMs());
    }

    @Test
    void comparisonReportsTotalsDnsWaitDivergenceAndOutcome() {
        Run original = Run.original(Fixtures.demo());
        Run branch = branches.branchWithDnsTimeout(original, 2, 500);
        RunComparison c = RunComparison.compare(original, branch);
        assertEquals(3080, c.left().totalTimeMs());
        assertEquals(580, c.right().totalTimeMs());
        assertEquals(3040L, c.left().dnsWaitMs());
        assertEquals(540L, c.right().dnsWaitMs());
        assertEquals(3, c.firstDivergence().index());
        assertEquals(3000, c.firstDivergence().left().timeMs());
        assertEquals(500, c.firstDivergence().right().timeMs());
        assertEquals(RequestOutcome.SUCCESS, c.left().outcome());
        assertEquals(RequestOutcome.SUCCESS, c.right().outcome());
        assertEquals(4, c.summaryLines().size());
        assertNull(RunComparison.compare(original, Run.original(Fixtures.demo())).firstDivergence());
    }
}
