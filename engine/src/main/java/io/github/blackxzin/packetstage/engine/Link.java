package io.github.blackxzin.packetstage.engine;

import java.util.Objects;

/** Link direcionado {@code fromId → toId} com latência fixa em ms. Imutável. */
public record Link(String fromId, String toId, long latencyMs) {

    public Link {
        Objects.requireNonNull(fromId, "fromId");
        Objects.requireNonNull(toId, "toId");
    }

    public Link withLatencyMs(long newLatencyMs) {
        return new Link(fromId, toId, newLatencyMs);
    }

    public boolean connects(String from, String to) {
        return fromId.equals(from) && toId.equals(to);
    }

    public boolean touches(String nodeId) {
        return fromId.equals(nodeId) || toId.equals(nodeId);
    }
}
