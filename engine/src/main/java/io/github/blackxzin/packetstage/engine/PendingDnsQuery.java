package io.github.blackxzin.packetstage.engine;

/** Consulta DNS enviada e ainda sem resposta aceita nem timeout. */
public record PendingDnsQuery(long queryId, String resolverId, long sentAtMs, long expiresAtMs, boolean secondary) {
}
