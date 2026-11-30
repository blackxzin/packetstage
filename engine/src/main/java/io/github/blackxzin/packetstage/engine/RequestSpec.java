package io.github.blackxzin.packetstage.engine;

import java.util.Objects;
import java.util.Optional;

/**
 * A requisição da demo: o cliente resolve {@code hostname} no resolvedor primário
 * (com fallback para o secundário, se houver) e faz um GET no servidor HTTP.
 *
 * @param secondaryResolverId pode ser {@code null} (sem fallback)
 * @param dnsTimeoutMs        prazo de cada consulta DNS, contado a partir do envio
 */
public record RequestSpec(String clientId, String hostname, String primaryResolverId,
                          String secondaryResolverId, String serverId, long dnsTimeoutMs) {

    public RequestSpec {
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(hostname, "hostname");
        Objects.requireNonNull(primaryResolverId, "primaryResolverId");
        Objects.requireNonNull(serverId, "serverId");
    }

    public Optional<String> secondaryResolver() {
        return Optional.ofNullable(secondaryResolverId);
    }

    public RequestSpec withClientId(String v) {
        return new RequestSpec(v, hostname, primaryResolverId, secondaryResolverId, serverId, dnsTimeoutMs);
    }

    public RequestSpec withHostname(String v) {
        return new RequestSpec(clientId, v, primaryResolverId, secondaryResolverId, serverId, dnsTimeoutMs);
    }

    public RequestSpec withPrimaryResolverId(String v) {
        return new RequestSpec(clientId, hostname, v, secondaryResolverId, serverId, dnsTimeoutMs);
    }

    public RequestSpec withSecondaryResolverId(String v) {
        return new RequestSpec(clientId, hostname, primaryResolverId, v, serverId, dnsTimeoutMs);
    }

    public RequestSpec withServerId(String v) {
        return new RequestSpec(clientId, hostname, primaryResolverId, secondaryResolverId, v, dnsTimeoutMs);
    }

    public RequestSpec withDnsTimeoutMs(long v) {
        return new RequestSpec(clientId, hostname, primaryResolverId, secondaryResolverId, serverId, v);
    }
}
