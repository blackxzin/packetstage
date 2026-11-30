package io.github.blackxzin.packetstage.engine;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/** Fila de eventos ordenada por (tempo, sequência). Empates no mesmo ms saem na ordem de agendamento. */
final class EventQueue {

    /** Ação interna agendada. */
    sealed interface Action permits StartRequest, Send, Deliver, Timeout, StartSecondary, Fail, Marker {
    }

    record StartRequest() implements Action {
    }

    record Send(MessageKind kind, String fromId, String toId, long queryId) implements Action {
    }

    record Deliver(MessageInfo message, long queryId) implements Action {
    }

    record Timeout(long queryId, long token) implements Action {
    }

    record StartSecondary() implements Action {
    }

    record Fail(String reason) implements Action {
    }

    /** Usado apenas em testes de ordenação. */
    record Marker(String label) implements Action {
    }

    record Scheduled(long timeMs, long seq, Action action) {
    }

    static final Comparator<Scheduled> ORDER =
            Comparator.comparingLong(Scheduled::timeMs).thenComparingLong(Scheduled::seq);

    private final PriorityQueue<Scheduled> queue = new PriorityQueue<>(ORDER);
    private long nextSeq;

    Scheduled schedule(long timeMs, Action action) {
        Scheduled s = new Scheduled(timeMs, nextSeq++, action);
        queue.add(s);
        return s;
    }

    Scheduled poll() {
        return queue.poll();
    }

    Scheduled peek() {
        return queue.peek();
    }

    boolean isEmpty() {
        return queue.isEmpty();
    }

    int size() {
        return queue.size();
    }

    boolean removeIf(Predicate<Scheduled> filter) {
        return queue.removeIf(filter);
    }
}
