package io.github.blackxzin.packetstage.engine;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static io.github.blackxzin.packetstage.engine.EventType.*;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationTest {

    @Test
    void demoFallbackMatchesExpectedNumbers() {
        Run run = Run.original(Fixtures.demo());
        RunResult r = run.result();
        assertEquals(RequestOutcome.SUCCESS, r.outcome());
        assertEquals(200, r.httpStatus());
        assertEquals(3040L, r.dnsResolvedAtMs());
        assertEquals(3040L, r.dnsWaitMs());
        assertEquals(3080L, r.httpResponseAtMs());
        assertEquals(3080L, r.totalTimeMs());
        assertEquals(SECONDARY_DNS, r.resolvedById());
        List<EventType> types = run.timeline().events().stream().map(TimelineEvent::type).toList();
        assertEquals(List.of(REQUEST_STARTED, MESSAGE_SENT, MESSAGE_ARRIVED, TIMEOUT_EXPIRED,
                SECONDARY_QUERY_STARTED, MESSAGE_SENT, MESSAGE_ARRIVED, MESSAGE_SENT, DNS_RESPONSE,
                MESSAGE_SENT, MESSAGE_ARRIVED, MESSAGE_SENT, HTTP_RESPONSE), types);
        List<Long> times = run.timeline().events().stream().map(TimelineEvent::timeMs).toList();
        assertEquals(List.of(0L, 0L, 20L, 3000L, 3000L, 3000L, 3020L, 3020L, 3040L, 3040L, 3060L, 3060L, 3080L),
                times);
    }

    @Test
    void unavailableResolverReceivesQueryAndNeverAnswers() {
        Run run = Run.original(Fixtures.demo());
        TimelineEvent arrived = run.timeline().get(Fixtures.primaryReceivedIndex(run));
        assertEquals(20, arrived.timeMs());
        assertTrue(arrived.description().contains("indisponível"));
        assertTrue(run.timeline().events().stream().noneMatch(e -> PRIMARY_DNS.equals(e.originId())
                && e.type() == MESSAGE_SENT), "DNS Principal não pode responder");
    }

    @Test
    void timelineIsDeterministicAndWellFormed() {
        Timeline a = Run.original(Fixtures.demo()).timeline();
        Timeline b = Run.original(Fixtures.demo()).timeline();
        assertEquals(a, b);
        long prev = -1;
        for (int i = 0; i < a.size(); i++) {
            TimelineEvent e = a.get(i);
            assertEquals(i, e.index());
            assertTrue(e.timeMs() >= prev);
            prev = e.timeMs();
            assertEquals(Simulation.REQUEST_ID, e.requestId());
            assertFalse(e.description().isBlank());
            assertNotNull(e.originId());
            assertNotNull(e.type());
            assertNotNull(e.waitingReason());
        }
    }

    @Test
    void runsToEndWithoutRealClock() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> new Simulation(Fixtures.demo()).runToEnd());
    }

    @Test
    void dnsAnsweredBeforeTimeoutSkipsSecondaryAndIgnoresOldTimeout() {
        Run run = Run.original(Fixtures.primaryAvailable());
        RunResult r = run.result();
        assertEquals(40L, r.dnsResolvedAtMs());
        assertEquals(80L, r.httpResponseAtMs());
        assertEquals(PRIMARY_DNS, r.resolvedById());
        assertEquals(0, run.timeline().count(SECONDARY_QUERY_STARTED));
        assertEquals(0, run.timeline().count(TIMEOUT_EXPIRED));
        assertEquals(1, Fixtures.countHttpRequests(run.timeline()));
        assertEquals(80L, run.endTimeMs(), "o timeout antigo em 3000 ms foi invalidado");
    }

    @Test
    void lateResponseIsIgnoredAndDoesNotStartSecondHttpRequest() {
        // primário disponível, mas com link lento: resposta chega em 4000 ms; timeout 500 ms
        Scenario s = Fixtures.withTimeout(Fixtures.primaryAvailable(), 500);
        s = s.withTopology(s.topology().withBidirectionalLink(CLIENT, PRIMARY_DNS, 2000));
        Run run = Run.original(s);
        RunResult r = run.result();
        assertEquals(540L, r.dnsResolvedAtMs());
        assertEquals(580L, r.httpResponseAtMs());
        assertEquals(SECONDARY_DNS, r.resolvedById());
        TimelineEvent late = run.timeline().first(LATE_RESPONSE_IGNORED).orElseThrow();
        assertEquals(4000, late.timeMs());
        assertEquals(PRIMARY_DNS, late.originId());
        assertEquals(1, Fixtures.countHttpRequests(run.timeline()));
        assertEquals(1, run.timeline().count(HTTP_RESPONSE));
    }

    @Test
    void lateResponseAfterTimeoutButBeforeSecondaryIsStillIgnored() {
        // primário responde em 1000 ms (chega em 1040), timeout 800: a consulta já expirou em 800;
        // secundário consultado em 800 com link de 300 ms responde em 1400
        Scenario s = Fixtures.withTimeout(
                Fixtures.withNode(Fixtures.demo(), PRIMARY_DNS, n -> n.withAvailable(true).withResponseDelayMs(1000)),
                800);
        s = s.withTopology(s.topology().withBidirectionalLink(CLIENT, SECONDARY_DNS, 300));
        Run run = Run.original(s);
        TimelineEvent late = run.timeline().first(LATE_RESPONSE_IGNORED).orElseThrow();
        assertEquals(1040, late.timeMs());
        assertTrue(late.description().contains("expirou"));
        assertEquals(1400L, run.result().dnsResolvedAtMs());
        assertEquals(1, Fixtures.countHttpRequests(run.timeline()));
    }

    @Test
    void bothResolversDownFailsWithoutHttp() {
        Scenario s = Fixtures.withNode(Fixtures.demo(), SECONDARY_DNS, n -> n.withAvailable(false));
        Run run = Run.original(s);
        assertEquals(RequestOutcome.DNS_FAILED, run.result().outcome());
        assertNull(run.result().httpStatus());
        assertEquals(6000L, run.result().totalTimeMs());
        assertEquals(0, Fixtures.countHttpRequests(run.timeline()));
        assertEquals(1, run.timeline().count(REQUEST_FAILED));
    }

    @Test
    void missingLinkDropsMessageAndFallbackStillWorks() {
        Scenario s = Fixtures.demo();
        s = s.withTopology(s.topology().withoutLink(CLIENT, PRIMARY_DNS));
        Run run = Run.original(s);
        assertEquals(1, run.timeline().count(MESSAGE_DROPPED));
        assertEquals(3040L, run.result().dnsResolvedAtMs());
    }

    @Test
    void stateExplainsWaitingAndShowsMessagesInTransit() {
        Run run = Run.original(Fixtures.demo());
        SimulationState at1000 = run.stateAtTime(1000);
        assertTrue(at1000.waitingReason().contains("DNS Principal"), at1000.waitingReason());
        assertTrue(at1000.waitingReason().contains("3000 ms"), at1000.waitingReason());
        assertTrue(at1000.waitingReason().contains("indisponível"), at1000.waitingReason());
        assertEquals(3000, at1000.pendingDnsQuery().expiresAtMs());

        SimulationState at10 = run.stateAtTime(10);
        assertEquals(1, at10.inTransit().size());
        MessageInfo m = at10.inTransit().get(0);
        assertEquals(CLIENT, m.fromId());
        assertEquals(PRIMARY_DNS, m.toId());
        assertEquals(0, m.sentAtMs());
        assertEquals(20, m.arrivesAtMs());
        assertEquals(0.5, m.progressAt(10), 1e-9);
        assertEquals(List.of(m), run.inTransitAt(10));
        assertEquals(List.of(m), run.timeline().inTransitAfter(1));
        assertTrue(run.timeline().inTransitAfter(2).isEmpty());
    }

    @Test
    void initialStateIsEmpty() {
        SimulationState s = Run.original(Fixtures.demo()).stateAt(-1);
        assertEquals(-1, s.lastEventIndex());
        assertEquals(0, s.timeMs());
        assertTrue(s.inTransit().isEmpty());
        assertEquals(RequestOutcome.NOT_STARTED, s.result().outcome());
    }

    @Test
    void invalidScenarioIsRejected() {
        Scenario bad = Fixtures.withTimeout(Fixtures.demo(), 0);
        InvalidScenarioException e = assertThrows(InvalidScenarioException.class, () -> new Simulation(bad));
        assertTrue(e.getMessage().contains("request.dnsTimeoutMs"));
    }

    @Test
    void domainObjectsAreImmutable() {
        Scenario s = Fixtures.demo();
        Node primary = s.topology().requireNode(PRIMARY_DNS);
        Node moved = primary.withPosition(1, 2);
        assertNotSame(primary, moved);
        assertEquals(420, primary.x());
        Topology t2 = s.topology().withoutNode(PRIMARY_DNS);
        assertTrue(s.topology().node(PRIMARY_DNS).isPresent());
        assertTrue(t2.node(PRIMARY_DNS).isEmpty());
        assertTrue(t2.links().stream().noneMatch(l -> l.touches(PRIMARY_DNS)));
        assertThrows(UnsupportedOperationException.class, () -> s.topology().nodes().add(primary));
    }
}
