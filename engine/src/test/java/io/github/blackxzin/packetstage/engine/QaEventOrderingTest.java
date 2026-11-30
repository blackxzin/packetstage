package io.github.blackxzin.packetstage.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ENG-01..04, GEN-03, GEN-04. */
class QaEventOrderingTest {

    private static String label(EventQueue.Scheduled s) {
        return ((EventQueue.Marker) s.action()).label();
    }

    @Test
    @DisplayName("ENG-01/03: empate no mesmo ms sai na ordem de agendamento, intercalado com outros instantes")
    void sameMillisecondKeepsSchedulingOrder() {
        EventQueue q = new EventQueue();
        q.schedule(50, new EventQueue.Marker("a50"));
        q.schedule(10, new EventQueue.Marker("a10"));
        q.schedule(50, new EventQueue.Marker("b50"));
        q.schedule(10, new EventQueue.Marker("b10"));
        q.schedule(50, new EventQueue.Marker("c50"));
        q.schedule(0, new EventQueue.Marker("a0"));
        q.schedule(10, new EventQueue.Marker("c10"));

        List<String> out = new ArrayList<>();
        while (!q.isEmpty()) {
            out.add(label(q.poll()));
        }
        assertEquals(List.of("a0", "a10", "b10", "c10", "a50", "b50", "c50"), out);
    }

    @Test
    @DisplayName("ENG-03: ordem estável com 1000 eventos no mesmo ms")
    void manyTiesStable() {
        EventQueue q = new EventQueue();
        for (int i = 0; i < 1000; i++) {
            q.schedule(7, new EventQueue.Marker(Integer.toString(i)));
        }
        for (int i = 0; i < 1000; i++) {
            assertEquals(Integer.toString(i), label(q.poll()));
        }
    }

    @Test
    @DisplayName("ENG-04: índices contíguos e tempos não decrescentes")
    void indicesContiguousAndTimeMonotonic() {
        Timeline t = QaFixtures.run(QaFixtures.demo());
        for (int i = 0; i < t.size(); i++) {
            assertEquals(i, t.get(i).index());
            if (i > 0) {
                assertTrue(t.get(i).timeMs() >= t.get(i - 1).timeMs(), "tempo decresceu no evento " + i);
            }
        }
    }

    @Test
    @DisplayName("GEN-03: duas execuções do mesmo cenário produzem linhas do tempo idênticas")
    void deterministic() {
        Timeline a = QaFixtures.run(QaFixtures.demo());
        Timeline b = QaFixtures.run(QaFixtures.demo());
        assertEquals(a, b);
    }

    @Test
    @DisplayName("GEN-04: 3000 ms virtuais rodam sem relógio real")
    void noRealClock() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            Scenario s = QaFixtures.timeout(QaFixtures.demo(), ScenarioValidator.MAX_TIME_MS);
            Timeline t = QaFixtures.run(s);
            assertEquals(ScenarioValidator.MAX_TIME_MS + 80, t.last().orElseThrow().timeMs());
        });
    }

    @Test
    @DisplayName("ENG-15/19: todos os eventos têm requestId, origem, tipo e descrição")
    void eventFields() {
        for (TimelineEvent e : QaFixtures.run(QaFixtures.demo()).events()) {
            assertEquals(Simulation.REQUEST_ID, e.requestId());
            assertTrue(e.originId() != null && !e.originId().isBlank());
            assertTrue(e.type() != null);
            assertTrue(e.description() != null && !e.description().isBlank());
            assertTrue(e.waitingReason() != null && !e.waitingReason().isBlank());
        }
    }
}
