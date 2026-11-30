package io.github.blackxzin.packetstage.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.*;
import static org.junit.jupiter.api.Assertions.*;

class ScenarioValidatorTest {

    private static String joined(Scenario s) {
        return String.join("\n", s.validate().stream().map(ValidationError::message).toList());
    }

    @Test
    void sampleIsValid() {
        assertEquals(List.of(), Fixtures.demo().validate());
    }

    @Test
    void duplicateIdMissingNodeBadTimesAndVersion() {
        Scenario s = Fixtures.demo();
        Topology t = new Topology(
                new java.util.ArrayList<>(s.topology().nodes()) {{
                    add(Node.of(API, "API 2", NodeType.HTTP_SERVER, 0, 0));
                }},
                List.of(new Link(CLIENT, "fantasma", 20), new Link(CLIENT, API, -5)));
        String msg = joined(s.withTopology(t).withRequest(s.request().withDnsTimeoutMs(-1)));
        assertTrue(msg.contains("ID de nó duplicado: \"api\""), msg);
        assertTrue(msg.contains("nó inexistente: \"fantasma\""), msg);
        assertTrue(msg.contains("links[1].latencyMs: -5"), msg);
        assertTrue(msg.contains("request.dnsTimeoutMs"), msg);

        String v = joined(new Scenario(2, "x", s.topology(), s.request()));
        assertTrue(v.contains("Versão do cenário incompatível: 2"), v);
    }

    @Test
    void wrongNodeTypeInRequest() {
        Scenario s = Fixtures.demo();
        String msg = joined(s.withRequest(s.request().withPrimaryResolverId(API)));
        assertTrue(msg.contains("request.primaryResolverId"), msg);
        assertTrue(msg.contains("DNS_RESOLVER"), msg);
        String missing = joined(s.withRequest(s.request().withServerId("nada")));
        assertTrue(missing.contains("request.serverId: \"nada\""), missing);
    }

    @Test
    void tooLargeTimeIsRejected() {
        Scenario s = Fixtures.withTimeout(Fixtures.demo(), ScenarioValidator.MAX_TIME_MS + 1);
        assertTrue(joined(s).contains("máximo"));
    }
}
