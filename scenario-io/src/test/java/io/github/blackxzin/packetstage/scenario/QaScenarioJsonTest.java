package io.github.blackxzin.packetstage.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.blackxzin.packetstage.engine.Link;
import io.github.blackxzin.packetstage.engine.Run;
import io.github.blackxzin.packetstage.engine.SampleScenarios;
import io.github.blackxzin.packetstage.engine.Scenario;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** IO-01..IO-23 (docs/TEST-PLAN.md). */
class QaScenarioJsonTest {

    private static final String VALID = """
            {
              "version": 1,
              "name": "Fallback de DNS",
              "nodes": [
                {"id": "cliente", "name": "Cliente", "type": "CLIENT", "x": 120, "y": 240},
                {"id": "dns-principal", "name": "DNS Principal", "type": "DNS_RESOLVER", "x": 420, "y": 100, "available": false},
                {"id": "dns-secundario", "name": "DNS Secundário", "type": "DNS_RESOLVER", "x": 420, "y": 380},
                {"id": "api", "name": "API", "type": "HTTP_SERVER", "x": 720, "y": 240}
              ],
              "links": [
                {"from": "cliente", "to": "dns-principal", "latencyMs": 20},
                {"from": "dns-principal", "to": "cliente", "latencyMs": 20},
                {"from": "cliente", "to": "dns-secundario", "latencyMs": 20},
                {"from": "dns-secundario", "to": "cliente", "latencyMs": 20},
                {"from": "cliente", "to": "api", "latencyMs": 20},
                {"from": "api", "to": "cliente", "latencyMs": 20}
              ],
              "request": {
                "clientId": "cliente", "hostname": "api.exemplo.com",
                "primaryResolverId": "dns-principal", "secondaryResolverId": "dns-secundario",
                "serverId": "api", "dnsTimeoutMs": 3000
              }
            }
            """;

    private static String errorOf(String json) {
        ScenarioFormatException ex = assertThrows(ScenarioFormatException.class, () -> ScenarioJson.parse(json));
        String msg = ex.getMessage();
        assertFalse(msg.contains("com.fasterxml") || msg.contains("Exception") || msg.contains("\tat "),
                "mensagem vaza detalhe interno: " + msg);
        assertEquals(ScenarioJson.validate(json), ex.errors());
        return msg;
    }

    private static void assertError(String json, String... fragments) {
        String msg = errorOf(json);
        for (String f : fragments) {
            assertTrue(msg.contains(f), "esperava \"" + f + "\" em: " + msg);
        }
    }

    // ------------------------------------------------------------ caminho feliz

    @Test
    @DisplayName("IO-01/03: cenário de exemplo lido e executado dá 3040/3080")
    void readValid() throws Exception {
        Scenario s = ScenarioJson.parse(VALID);
        assertEquals(SampleScenarios.dnsFallback(), s);
        Run r = Run.original(s);
        assertEquals(3040L, r.result().dnsResolvedAtMs());
        assertEquals(3080L, r.result().httpResponseAtMs());
        assertTrue(ScenarioJson.validate(VALID).isEmpty());
    }

    @Test
    @DisplayName("IO-01: examples/dns-fallback.json existe e equivale ao SampleScenarios")
    void exampleFile() throws Exception {
        Path example = Path.of(System.getProperty("user.dir")).resolveSibling("examples").resolve("dns-fallback.json");
        assertTrue(Files.isRegularFile(example), "arquivo ausente: " + example);
        assertEquals(SampleScenarios.dnsFallback(), ScenarioJson.read(example));
    }

    @Test
    @DisplayName("IO-02: round-trip ler → escrever → ler")
    void roundTrip() throws Exception {
        Scenario s = SampleScenarios.dnsFallback();
        String json = ScenarioJson.toJson(s);
        assertEquals(s, ScenarioJson.parse(json));
        assertEquals(json, ScenarioJson.toJson(ScenarioJson.parse(json)));
    }

    @Test
    @DisplayName("IO-04: exportar cenário editado preserva latência, posição fracionária, disponibilidade e sem secundário")
    void exportEdited(@TempDir Path dir) throws Exception {
        Scenario base = SampleScenarios.dnsFallback();
        Scenario edited = base
                .withTopology(base.topology()
                        .withLink(new Link("cliente", "api", 75))
                        .withNode(base.topology().requireNode("api").withPosition(10.25, -3.5).withResponseDelayMs(12))
                        .withNode(base.topology().requireNode("dns-principal").withAvailable(true)))
                .withRequest(base.request().withSecondaryResolverId(null).withDnsTimeoutMs(1234));
        Path file = dir.resolve("saida.json");
        ScenarioJson.write(edited, file);
        assertEquals(edited, ScenarioJson.read(file));
        try (var files = Files.list(dir)) {
            assertEquals(List.of(file), files.toList(), "arquivo temporário sobrou na pasta");
        }
        // sobrescrever arquivo existente
        ScenarioJson.write(base, file);
        assertEquals(base, ScenarioJson.read(file));
    }

    @Test
    @DisplayName("Exportar cenário inválido é recusado")
    void exportInvalid() {
        Scenario bad = SampleScenarios.dnsFallback().withRequest(
                SampleScenarios.dnsFallback().request().withDnsTimeoutMs(-1));
        assertThrows(ScenarioFormatException.class, () -> ScenarioJson.toJson(bad));
    }

    @Test
    @DisplayName("IO-21: campos desconhecidos são ignorados")
    void unknownFieldsIgnored() throws Exception {
        String json = VALID.replace("\"version\": 1,", "\"version\": 1, \"autor\": \"qa\", \"extra\": {\"a\": [1]},");
        assertEquals(SampleScenarios.dnsFallback(), ScenarioJson.parse(json));
    }

    @Test
    @DisplayName("BOM UTF-8 no início é aceito")
    void bom() throws Exception {
        byte[] bytes = ("﻿" + VALID).getBytes(StandardCharsets.UTF_8);
        assertEquals(SampleScenarios.dnsFallback(), ScenarioJson.read(new ByteArrayInputStream(bytes)));
    }

    // ------------------------------------------------------------ inválidos

    @Test
    @DisplayName("IO-10: link para nó inexistente")
    void linkMissingNode() {
        assertError(VALID.replace("\"to\": \"api\"", "\"to\": \"fantasma\""), "fantasma", "inexistente");
    }

    @Test
    @DisplayName("IO-11: requisição referencia nó inexistente")
    void requestMissingNode() {
        assertError(VALID.replace("\"serverId\": \"api\"", "\"serverId\": \"nada\""), "request.serverId", "nada");
    }

    @Test
    @DisplayName("IO-12: ID duplicado")
    void duplicateId() {
        assertError(VALID.replace("\"id\": \"dns-secundario\"", "\"id\": \"dns-principal\""),
                "duplicado", "dns-principal");
    }

    @Test
    @DisplayName("IO-13: latência negativa")
    void negativeLatency() {
        assertError(VALID.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": -20"), "links[0].latencyMs", "-20");
    }

    @Test
    @DisplayName("IO-14: timeout zero")
    void zeroTimeout() {
        assertError(VALID.replace("\"dnsTimeoutMs\": 3000", "\"dnsTimeoutMs\": 0"), "request.dnsTimeoutMs");
    }

    @ParameterizedTest(name = "IO-15/16: latência {0}")
    @ValueSource(strings = {"\"abc\"", "\"20\"", "1.5", "1e20", "true", "[20]", "{}", "99999999999999999999999"})
    void nonNumericOrBadTime(String value) {
        assertError(VALID.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": " + value), "links[0].latencyMs");
    }

    @Test
    @DisplayName("IO-16: tempo inteiro acima de 24 h")
    void timeAboveMax() {
        assertError(VALID.replace("\"dnsTimeoutMs\": 3000", "\"dnsTimeoutMs\": 86400001"), "request.dnsTimeoutMs",
                "máximo");
    }

    @Test
    @DisplayName("Campo obrigatório de tempo ausente")
    void missingTime() {
        assertError(VALID.replace(", \"dnsTimeoutMs\": 3000", ""), "request.dnsTimeoutMs", "ausente");
    }

    @ParameterizedTest(name = "IO-17: versão {0}")
    @ValueSource(strings = {"99", "0", "2", "-1"})
    void incompatibleVersion(String v) {
        assertError(VALID.replace("\"version\": 1", "\"version\": " + v), "incompatível", v);
    }

    @ParameterizedTest(name = "IO-17: versão inválida {0}")
    @ValueSource(strings = {"\"1\"", "1.0", "null", "[1]"})
    void invalidVersionType(String v) {
        String msg = errorOf(VALID.replace("\"version\": 1", "\"version\": " + v));
        assertTrue(msg.contains("version"), msg);
    }

    @Test
    @DisplayName("IO-17: versão ausente")
    void missingVersion() {
        assertError(VALID.replace("\"version\": 1,", ""), "version", "ausente");
    }

    @ParameterizedTest(name = "IO-18: arquivo vazio [{index}]")
    @ValueSource(strings = {"", " ", "\n\t\r\n", "﻿"})
    void emptyFile(String content) {
        assertError(content, "vazio");
    }

    @Test
    @DisplayName("IO-18: arquivo vazio em disco")
    void emptyFileOnDisk(@TempDir Path dir) throws Exception {
        Path f = Files.createFile(dir.resolve("vazio.json"));
        ScenarioFormatException ex = assertThrows(ScenarioFormatException.class, () -> ScenarioJson.read(f));
        assertTrue(ex.getMessage().contains("vazio"), ex.getMessage());
    }

    @Test
    @DisplayName("Arquivo inexistente e pasta")
    void missingFileAndDirectory(@TempDir Path dir) {
        assertTrue(assertThrows(ScenarioFormatException.class, () -> ScenarioJson.read(dir.resolve("nao.json")))
                .getMessage().contains("não encontrado"));
        assertTrue(assertThrows(ScenarioFormatException.class, () -> ScenarioJson.read(dir))
                .getMessage().contains("pasta"));
    }

    @ParameterizedTest(name = "IO-19: JSON malformado [{index}]")
    @ValueSource(strings = {"{", "{\"version\": 1,}", "[1,2", "nao é json", "{\"version\": 1} lixo"})
    void malformed(String json) {
        errorOf(json);
    }

    @Test
    @DisplayName("IO-19: erro de sintaxe informa linha e coluna")
    void malformedLocation() {
        assertError(VALID.replace("\"name\": \"Fallback de DNS\",", "\"name\": \"Fallback de DNS\""), "linha");
    }

    @Test
    @DisplayName("Raiz que não é objeto")
    void rootNotObject() {
        assertError("[]", "objeto");
        assertError("42", "objeto");
    }

    @Test
    @DisplayName("Campo repetido no mesmo objeto")
    void duplicateField() {
        assertError(VALID.replace("\"version\": 1,", "\"version\": 1, \"version\": 1,"), "repetido");
    }

    @Test
    @DisplayName("IO-20: tipo de nó desconhecido")
    void unknownType() {
        assertError(VALID.replace("\"type\": \"HTTP_SERVER\"", "\"type\": \"ROUTER\""), "ROUTER", "api");
    }

    @Test
    @DisplayName("IO-22: resolvedor apontando para nó de outro tipo")
    void wrongType() {
        assertError(VALID.replace("\"primaryResolverId\": \"dns-principal\"", "\"primaryResolverId\": \"api\""),
                "request.primaryResolverId");
    }

    @Test
    @DisplayName("Tipos errados em campos de texto, booleano e lista")
    void wrongFieldTypes() {
        assertError(VALID.replace("\"id\": \"api\"", "\"id\": 7"), "nodes[3].id");
        assertError(VALID.replace("\"available\": false", "\"available\": \"não\""), "nodes[1].available");
        assertError(VALID.replace("\"x\": 720", "\"x\": \"longe\""), "nodes[3].x");
        assertError(VALID.replaceFirst("\"nodes\": \\[", "\"nodes\": 5, \"_n\": ["), "nodes");
    }

    @Test
    @DisplayName("Vários erros são reportados juntos")
    void multipleErrors() {
        String json = VALID.replaceFirst("\"latencyMs\": 20", "\"latencyMs\": \"x\"")
                .replace("\"dnsTimeoutMs\": 3000", "\"dnsTimeoutMs\": \"y\"");
        assertTrue(ScenarioJson.validate(json).size() >= 2, ScenarioJson.validate(json).toString());
    }

    @Test
    @DisplayName("IO-23: aninhamento profundo é recusado sem estouro")
    void deepNesting() {
        String deep = "{\"version\": 1, \"x\": " + "[".repeat(5000) + "]".repeat(5000) + "}";
        assertError(deep, "limites");
    }

    @Test
    @DisplayName("IO-23: arquivo maior que 1 MiB é recusado")
    void tooLarge() {
        String big = "{\"version\": 1, \"pad\": \"" + "a".repeat(ScenarioJson.MAX_BYTES) + "\"}";
        assertError(big, "grande demais");
        ScenarioFormatException ex = assertThrows(ScenarioFormatException.class,
                () -> ScenarioJson.read(new ByteArrayInputStream(big.getBytes(StandardCharsets.UTF_8))));
        assertTrue(ex.getMessage().contains("grande demais"), ex.getMessage());
    }

    @Test
    @DisplayName("IO-23: texto e número gigantes são recusados")
    void hugeTextAndNumber() {
        errorOf(VALID.replace("\"Fallback de DNS\"", "\"" + "n".repeat(20_000) + "\""));
        errorOf(VALID.replace("\"Fallback de DNS\"", "\"" + "n".repeat(201) + "\""));
        errorOf(VALID.replace("\"x\": 720", "\"x\": 1" + "0".repeat(100)));
    }

    @Test
    @DisplayName("Lista de nós acima do limite é recusada")
    void tooManyNodes() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 501; i++) {
            sb.append(i == 0 ? "" : ",").append("{\"id\":\"n").append(i)
                    .append("\",\"name\":\"N\",\"type\":\"CLIENT\"}");
        }
        assertError(VALID.replaceFirst("\"nodes\": \\[", "\"nodes\": [" + sb + ","), "nodes", "500");
    }
}
