package io.github.blackxzin.packetstage.engine;

/** Cenários prontos. O mesmo conteúdo de {@code examples/dns-fallback.json}. */
public final class SampleScenarios {

    public static final String CLIENT = "cliente";
    public static final String PRIMARY_DNS = "dns-principal";
    public static final String SECONDARY_DNS = "dns-secundario";
    public static final String API = "api";

    private SampleScenarios() {
    }

    /** Demo: DNS Principal indisponível, 20 ms por link, timeout 3000 ms. */
    public static Scenario dnsFallback() {
        Topology topology = Topology.empty()
                .withNode(Node.of(CLIENT, "Cliente", NodeType.CLIENT, 120, 240))
                .withNode(Node.of(PRIMARY_DNS, "DNS Principal", NodeType.DNS_RESOLVER, 420, 100).withAvailable(false))
                .withNode(Node.of(SECONDARY_DNS, "DNS Secundário", NodeType.DNS_RESOLVER, 420, 380))
                .withNode(Node.of(API, "API", NodeType.HTTP_SERVER, 720, 240))
                .withBidirectionalLink(CLIENT, PRIMARY_DNS, 20)
                .withBidirectionalLink(CLIENT, SECONDARY_DNS, 20)
                .withBidirectionalLink(CLIENT, API, 20);
        RequestSpec request = new RequestSpec(CLIENT, "api.exemplo.com", PRIMARY_DNS, SECONDARY_DNS, API, 3000);
        return Scenario.of("Fallback de DNS", topology, request);
    }
}
