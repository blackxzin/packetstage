package io.github.blackxzin.packetstage.scenario;

import io.github.blackxzin.packetstage.engine.BranchService;
import io.github.blackxzin.packetstage.engine.Node;
import io.github.blackxzin.packetstage.engine.Run;
import io.github.blackxzin.packetstage.engine.SampleScenarios;
import io.github.blackxzin.packetstage.engine.Scenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static io.github.blackxzin.packetstage.engine.SampleScenarios.*;
import static org.junit.jupiter.api.Assertions.*;

class ScenarioJsonTest {

    /** Gradle roda os testes com o diretório do módulo como diretório de trabalho. */
    static final Path EXAMPLE = Path.of("..", "examples", "dns-fallback.json");

    @Test
    void exampleFileMatchesSampleScenarioAndRunsTheDemo() throws Exception {
        Scenario s = ScenarioJson.read(EXAMPLE);
        assertEquals(SampleScenarios.dnsFallback(), s);
        assertEquals(4, s.topology().nodes().size());
        assertFalse(s.topology().requireNode(PRIMARY_DNS).available());
        assertEquals(3000, s.request().dnsTimeoutMs());
        assertTrue(s.topology().links().stream().allMatch(l -> l.latencyMs() == 20));
        Run original = Run.original(s);
        assertEquals(3040L, original.result().dnsResolvedAtMs());
        assertEquals(3080L, original.result().httpResponseAtMs());
        Run branch = new BranchService().branchWithDnsTimeout(original, 2, 500);
        assertEquals(540L, branch.result().dnsResolvedAtMs());
        assertEquals(580L, branch.result().httpResponseAtMs());
    }

    @Test
    void roundTripPreservesEditedValues(@TempDir Path dir) throws Exception {
        Scenario edited = SampleScenarios.dnsFallback();
        edited = edited.withTopology(edited.topology()
                .withNode(edited.topology().requireNode(PRIMARY_DNS).withAvailable(true).withPosition(10.5, 20))
                .withBidirectionalLink(CLIENT, API, 35))
                .withRequest(edited.request().withDnsTimeoutMs(750));
        Path file = dir.resolve("editado.json");
        ScenarioJson.write(edited, file);
        Scenario back = ScenarioJson.read(file);
        assertEquals(edited, back);
        Node primary = back.topology().requireNode(PRIMARY_DNS);
        assertTrue(primary.available());
        assertEquals(10.5, primary.x());
        assertEquals(35, back.topology().link(CLIENT, API).orElseThrow().latencyMs());
        assertEquals(edited, ScenarioJson.parse(ScenarioJson.toJson(edited)));
    }

    @Test
    void scenarioWithoutSecondaryRoundTrips() throws Exception {
        Scenario s = SampleScenarios.dnsFallback();
        s = s.withRequest(s.request().withSecondaryResolverId(null));
        assertEquals(s, ScenarioJson.parse(ScenarioJson.toJson(s)));
    }

    @Test
    void exportRefusesInvalidScenario() {
        Scenario s = SampleScenarios.dnsFallback();
        Scenario bad = s.withRequest(s.request().withDnsTimeoutMs(0));
        ScenarioFormatException e = assertThrows(ScenarioFormatException.class, () -> ScenarioJson.toJson(bad));
        assertTrue(e.getMessage().contains("request.dnsTimeoutMs"));
    }

    @Test
    void unknownFieldsAreIgnored() throws Exception {
        String json = Files.readString(EXAMPLE).replaceFirst("\\{", "{ \"comentario\": \"extra\", ");
        assertEquals(SampleScenarios.dnsFallback(), ScenarioJson.parse(json));
    }

    @Test
    void readFromStreamAndMissingFile(@TempDir Path dir) throws Exception {
        byte[] bytes = Files.readAllBytes(EXAMPLE);
        assertEquals(SampleScenarios.dnsFallback(), ScenarioJson.read(new ByteArrayInputStream(bytes)));
        ScenarioFormatException e = assertThrows(ScenarioFormatException.class,
                () -> ScenarioJson.read(dir.resolve("nao-existe.json")));
        assertTrue(e.getMessage().contains("Arquivo não encontrado"));
        assertFalse(e.getMessage().contains(dir.toString()), "não vaza o caminho completo");
    }
}
