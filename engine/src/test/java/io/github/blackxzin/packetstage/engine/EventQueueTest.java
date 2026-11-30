package io.github.blackxzin.packetstage.engine;

import io.github.blackxzin.packetstage.engine.EventQueue.Marker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EventQueueTest {

    private static List<String> drain(EventQueue q) {
        List<String> out = new ArrayList<>();
        EventQueue.Scheduled s;
        while ((s = q.poll()) != null) {
            out.add(((Marker) s.action()).label());
        }
        return out;
    }

    @Test
    void simultaneousEventsLeaveInSchedulingOrder() {
        EventQueue q = new EventQueue();
        q.schedule(10, new Marker("a"));
        q.schedule(5, new Marker("x"));
        q.schedule(10, new Marker("b"));
        q.schedule(10, new Marker("c"));
        q.schedule(5, new Marker("y"));
        q.schedule(0, new Marker("z"));
        assertEquals(List.of("z", "x", "y", "a", "b", "c"), drain(q));
    }

    @Test
    void orderIsReproducible() {
        for (int run = 0; run < 20; run++) {
            EventQueue q = new EventQueue();
            for (int i = 0; i < 30; i++) {
                q.schedule(i % 3, new Marker(i % 3 + "-" + i));
            }
            List<String> out = drain(q);
            List<String> expected = new ArrayList<>();
            for (int t = 0; t < 3; t++) {
                for (int i = t; i < 30; i += 3) {
                    expected.add(t + "-" + i);
                }
            }
            assertEquals(expected, out);
        }
    }
}
