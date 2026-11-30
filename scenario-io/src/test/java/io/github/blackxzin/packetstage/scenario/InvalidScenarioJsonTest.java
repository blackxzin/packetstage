package io.github.blackxzin.packetstage.scenario;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InvalidScenarioJsonTest {

    static String example;

    @BeforeAll
    static void load() throws Exception {
        example = Files.readString(ScenarioJsonTest.EXAMPLE);
    }

    /** Afirma que é rejeitado com mensagem que contém todos os trechos e não contém nomes de classes Java. */
    private static String rejected(String json, String... expected) {
        ScenarioFormatException e = assertThrows(ScenarioFormatException.class, () -> ScenarioJson.parse(json));
        String msg = e.getMessage();
        for (String part : expected) {
            assertTrue(msg.contains(part), "mensagem deveria conter <" + part + ">: " + msg);
        }
        assertFalse(msg.contains("Exception"), msg);
        assertFalse(msg.contains("com.fasterxml"), msg);
        assertEquals(e.errors(), ScenarioJson.validate(json));
        return msg;
    }

    @Test
    void linkToMissingNode() {
        rejected(example.replace("\"to\": \"api\"", "\"to\": \"fantasma\""), "nó inexistente", "\"fantasma\"",
                "links[4].to");
    }

    @Test
    void requestReferencesMissingNode() {
        rejected(example.replace("\"serverId\": \"api\"", "\"serverId\": \"web\""), "request.serverId", "\"web\"");
        rejected(example.replace("\"clientId\": \"cliente\"", "\"clientId\": \"pc\""), "request.clientId", "\"pc\"");
    }

    @Test
    void duplicateNodeId() {
        rejected(example.replace("\"id\": \"api\"", "\"id\": \"cliente\""), "ID de nó duplicado", "\"cliente\"");
    }

    @Test
    void negativeLatency() {
        rejected(example.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": -5"), "links[0].latencyMs", "-5");
    }

    @Test
    void zeroOrNegativeTimeout() {
        rejected(example.replace("\"dnsTimeoutMs\": 3000", "\"dnsTimeoutMs\": 0"), "request.dnsTimeoutMs");
        rejected(example.replace("\"dnsTimeoutMs\": 3000", "\"dnsTimeoutMs\": -1"), "request.dnsTimeoutMs");
    }

    @Test
    void nonNumericFractionalAndHugeTimes() {
        rejected(example.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": \"abc\""), "links[0].latencyMs",
                "\"abc\"", "inteiro");
        rejected(example.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": 1.5"), "links[0].latencyMs", "1.5");
        rejected(example.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": 1e20"), "links[0].latencyMs");
        rejected(example.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": 100000000000000000000"),
                "links[0].latencyMs", "máximo");
        rejected(example.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": 90000000"), "links[0].latencyMs",
                "máximo");
    }

    @Test
    void incompatibleOrMissingVersion() {
        rejected(example.replace("\"version\": 1", "\"version\": 99"), "Versão do cenário incompatível: 99",
                "versão 1");
        rejected(example.replace("\"version\": 1,", ""), "version", "versão 1");
        rejected(example.replace("\"version\": 1", "\"version\": \"um\""), "version");
    }

    @Test
    void emptyFile(@TempDir Path dir) throws Exception {
        rejected("", "vazio");
        rejected("  \n\t ", "vazio");
        Path empty = Files.createFile(dir.resolve("vazio.json"));
        ScenarioFormatException e = assertThrows(ScenarioFormatException.class, () -> ScenarioJson.read(empty));
        assertTrue(e.getMessage().contains("vazio"));
    }

    @Test
    void malformedJson() {
        rejected("{ \"version\": 1, ", "JSON inválido", "linha 1");
        rejected("[1, 2", "JSON inválido");
        rejected(example + " {}", "conteúdo extra");
        rejected("[]", "objeto JSON de cenário");
    }

    @Test
    void duplicateJsonKey() {
        rejected("{ \"version\": 1, \"version\": 1 }", "Campo repetido");
    }

    @Test
    void unknownNodeType() {
        rejected(example.replace("\"type\": \"HTTP_SERVER\"", "\"type\": \"ROUTER\""), "Tipo de nó desconhecido",
                "\"ROUTER\"", "\"api\"");
    }

    @Test
    void resolverPointingToWrongNodeType() {
        rejected(example.replace("\"primaryResolverId\": \"dns-principal\"", "\"primaryResolverId\": \"api\""),
                "request.primaryResolverId", "\"api\"", "DNS_RESOLVER");
    }

    @Test
    void missingRequiredFieldsAndWrongTypes() {
        rejected(example.replace("\"name\": \"API\", ", ""), "nodes[3].name");
        rejected(example.replace("\"available\": true, \"responseDelayMs\": 0 }\n  ]",
                "\"available\": \"sim\", \"responseDelayMs\": 0 }\n  ]"), "nodes[3].available");
        rejected("{ \"version\": 1, \"nodes\": {}, \"links\": [], \"request\": 5 }", "nodes", "lista", "request");
    }

    @Test
    void oversizedAndDeeplyNestedInputFailsInAControlledWay() {
        String deep = "{\"version\":1,\"x\":" + "[".repeat(5000) + "]".repeat(5000) + "}";
        rejected(deep, "limites de segurança");
        byte[] big = new byte[ScenarioJson.MAX_BYTES + 10];
        java.util.Arrays.fill(big, (byte) ' ');
        ScenarioFormatException e = assertThrows(ScenarioFormatException.class,
                () -> ScenarioJson.read(new ByteArrayInputStream(big)));
        assertTrue(e.getMessage().contains("grande demais"));
        StringBuilder many = new StringBuilder("{\"version\":1,\"nodes\":[");
        for (int i = 0; i < 600; i++) {
            many.append(i == 0 ? "" : ",").append("{}");
        }
        many.append("],\"links\":[],\"request\":{}}");
        rejected(many.toString(), "máximo é 500");
    }

    @Test
    void allErrorsAreReportedTogether() {
        String json = example.replace("\"to\": \"api\"", "\"to\": \"fantasma\"")
                .replace("\"dnsTimeoutMs\": 3000", "\"dnsTimeoutMs\": 0");
        List<String> errors = ScenarioJson.validate(json);
        assertEquals(2, errors.size(), errors.toString());
    }
}
