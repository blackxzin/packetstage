package io.github.blackxzin.packetstage.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Predicate;

/** Linha do tempo imutável. */
public record Timeline(List<TimelineEvent> events) {

    public Timeline {
        events = List.copyOf(Objects.requireNonNull(events, "events"));
    }

    public static Timeline empty() {
        return new Timeline(List.of());
    }

    public int size() {
        return events.size();
    }

    public boolean isEmpty() {
        return events.isEmpty();
    }

    public TimelineEvent get(int index) {
        return events.get(index);
    }

    public Optional<TimelineEvent> last() {
        return events.isEmpty() ? Optional.empty() : Optional.of(events.get(events.size() - 1));
    }

    /** Prefixo até {@code index} inclusive; {@code -1} = vazio. */
    public Timeline upTo(int index) {
        return new Timeline(events.subList(0, Math.max(0, Math.min(index + 1, events.size()))));
    }

    public OptionalInt indexOf(Predicate<TimelineEvent> predicate) {
        for (TimelineEvent e : events) {
            if (predicate.test(e)) {
                return OptionalInt.of(e.index());
            }
        }
        return OptionalInt.empty();
    }

    public Optional<TimelineEvent> first(EventType type) {
        return events.stream().filter(e -> e.type() == type).findFirst();
    }

    public long count(EventType type) {
        return events.stream().filter(e -> e.type() == type).count();
    }

    /** Todas as mensagens enviadas (uma por evento MESSAGE_SENT). */
    public List<MessageInfo> messages() {
        return events.stream().filter(e -> e.type() == EventType.MESSAGE_SENT).map(TimelineEvent::message).toList();
    }

    /** Mensagens em trânsito por tempo virtual (para animação suave entre eventos). */
    public List<MessageInfo> inTransitAt(long timeMs) {
        return messages().stream().filter(m -> m.isInTransitAt(timeMs)).toList();
    }

    /**
     * Mensagens em trânsito logo após o evento {@code index} (exato mesmo com eventos no mesmo ms):
     * enviadas até {@code index} e ainda não entregues até {@code index}.
     */
    public List<MessageInfo> inTransitAfter(int index) {
        Map<Long, MessageInfo> open = new HashMap<>();
        java.util.List<Long> order = new java.util.ArrayList<>();
        for (int i = 0; i <= Math.min(index, events.size() - 1); i++) {
            TimelineEvent e = events.get(i);
            if (e.message() == null) {
                continue;
            }
            if (e.type() == EventType.MESSAGE_SENT) {
                open.put(e.message().id(), e.message());
                order.add(e.message().id());
            } else {
                open.remove(e.message().id());
            }
        }
        return order.stream().filter(open::containsKey).map(open::get).toList();
    }
}
