package io.github.blackxzin.packetstage.engine;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.API;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.CLIENT;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.PRIMARY_DNS;
import static io.github.blackxzin.packetstage.engine.SampleScenarios.SECONDARY_DNS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** IO-10..IO-17, IO-20, IO-22 no nível semântico (engine). */
class QaScenarioValidatorTest {

    private final Scenario demo = QaFixtures.demo();

    private static String onlyError(Scenario s) {
        List<ValidationError> errors = s.validate();
        assertEquals(1, errors.size(), errors.toString());
        return errors.get(0).path() + " | " + errors.get(0).message();
    }

    @Test
    void demoIsValid() {
        assertTrue(demo.validate().isEmpty(), demo.validate().toString());
    }

    @Test
    @DisplayName("IO-10: link para nó inexistente cita o ID")
    void linkToMissingNode() {
        Scenario s = demo.withTopology(demo.topology().withLink(new Link(CLIENT, "fantasma", 20)));
        String e = onlyError(s);
        assertTrue(e.contains("fantasma") && e.contains("inexistente"), e);
    }

    @Test
    @DisplayName("IO-11: requisição referencia nó inexistente")
    void requestMissingNode() {
        String e = onlyError(demo.withRequest(demo.request().withServerId("nao-existe")));
        assertTrue(e.contains("request.serverId") && e.contains("nao-existe"), e);
    }

    @Test
    @DisplayName("IO-12: ID duplicado")
    void duplicateId() {
        List<Node> nodes = new ArrayList<>(demo.topology().nodes());
        nodes.add(Node.of(API, "API 2", NodeType.HTTP_SERVER, 0, 0));
        Scenario s = demo.withTopology(new Topology(nodes, demo.topology().links()));
        String e = onlyError(s);
        assertTrue(e.contains("duplicado") && e.contains("\"api\""), e);
    }

    @Test
    @DisplayName("IO-13: latência negativa")
    void negativeLatency() {
        String e = onlyError(demo.withTopology(demo.topology().withLink(new Link(CLIENT, API, -1))));
        assertTrue(e.contains("latencyMs") && e.contains("-1"), e);
    }

    @Test
    @DisplayName("IO-14: timeout zero ou negativo")
    void badTimeout() {
        assertTrue(onlyError(QaFixtures.timeout(demo, 0)).contains("request.dnsTimeoutMs"));
        assertTrue(onlyError(QaFixtures.timeout(demo, -100)).contains("request.dnsTimeoutMs"));
    }

    @Test
    @DisplayName("IO-16: tempo gigante acima de 24 h")
    void hugeTime() {
        String e = onlyError(QaFixtures.timeout(demo, ScenarioValidator.MAX_TIME_MS + 1));
        assertTrue(e.contains("máximo"), e);
        assertTrue(QaFixtures.timeout(demo, ScenarioValidator.MAX_TIME_MS).validate().isEmpty());
    }

    @Test
    @DisplayName("IO-17: versão incompatível")
    void incompatibleVersion() {
        Scenario s = new Scenario(99, demo.name(), demo.topology(), demo.request());
        String e = onlyError(s);
        assertTrue(e.contains("99") && e.contains("incompatível") && e.contains("1"), e);
    }

    @Test
    @DisplayName("IO-22: resolvedor apontando para nó de outro tipo")
    void wrongType() {
        String e = onlyError(demo.withRequest(demo.request().withPrimaryResolverId(API)));
        assertTrue(e.contains("request.primaryResolverId") && e.contains("DNS_RESOLVER"), e);
    }

    @Test
    @DisplayName("Secundário igual ao primário")
    void secondaryEqualsPrimary() {
        String e = onlyError(demo.withRequest(demo.request().withSecondaryResolverId(PRIMARY_DNS)));
        assertTrue(e.contains("secondaryResolverId"), e);
    }

    @Test
    @DisplayName("Self-loop, link duplicado, ID vazio, nome vazio, hostname vazio, posição NaN")
    void miscellaneous() {
        assertTrue(onlyError(demo.withTopology(demo.topology().withLink(new Link(API, API, 1))))
                .contains("ele mesmo"));
        List<Link> links = new ArrayList<>(demo.topology().links());
        links.add(new Link(CLIENT, API, 20));
        assertTrue(onlyError(demo.withTopology(new Topology(demo.topology().nodes(), links))).contains("duplicado"));
        assertTrue(onlyError(QaFixtures.withNode(demo, SECONDARY_DNS, n -> n.withName(" "))).contains("sem nome"));
        assertTrue(onlyError(demo.withRequest(demo.request().withHostname(""))).contains("hostname"));
        assertTrue(onlyError(QaFixtures.withNode(demo, API, n -> n.withPosition(Double.NaN, 0)))
                .contains("finitos"));
        assertTrue(onlyError(QaFixtures.withNode(demo, API, n -> n.withResponseDelayMs(-1)))
                .contains("responseDelayMs"));
    }

    @Test
    @DisplayName("Vários erros são reportados juntos")
    void multipleErrors() {
        Scenario s = QaFixtures.timeout(demo, -1)
                .withTopology(demo.topology().withLink(new Link(CLIENT, "x", -3)));
        assertTrue(s.validate().size() >= 3, s.validate().toString());
    }
}
