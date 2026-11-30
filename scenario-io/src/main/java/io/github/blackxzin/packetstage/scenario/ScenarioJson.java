package io.github.blackxzin.packetstage.scenario;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.exc.StreamConstraintsException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.blackxzin.packetstage.engine.Scenario;
import io.github.blackxzin.packetstage.engine.ValidationError;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * Leitura, escrita e validação de cenários JSON (formato versão 1, ver docs/SIMULATION.md).
 * Todo cenário devolvido por {@code read}/{@code parse} já passou pela validação completa.
 */
public final class ScenarioJson {

    /** Tamanho máximo aceito na importação (1 MiB), aplicado durante a leitura. */
    public static final int MAX_BYTES = 1024 * 1024;

    static final ObjectMapper MAPPER = JsonMapper.builder(JsonFactory.builder()
                    .streamReadConstraints(StreamReadConstraints.builder()
                            .maxNestingDepth(32)
                            .maxStringLength(10_000)
                            .maxNumberLength(40)
                            .maxDocumentLength(MAX_BYTES)
                            .build())
                    .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                    .build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private ScenarioJson() {
    }

    // ------------------------------------------------------------------ leitura

    public static Scenario read(Path file) throws ScenarioFormatException {
        String shown = file.getFileName() == null ? "(sem nome)" : file.getFileName().toString();
        if (Files.isDirectory(file)) {
            throw new ScenarioFormatException("\"" + shown + "\" é uma pasta, não um arquivo de cenário.");
        }
        try (InputStream in = Files.newInputStream(file)) {
            return read(in);
        } catch (NoSuchFileException e) {
            throw new ScenarioFormatException("Arquivo não encontrado: \"" + shown + "\".");
        } catch (IOException e) {
            throw new ScenarioFormatException("Não foi possível ler o arquivo \"" + shown + "\".");
        }
    }

    /** Lê no máximo {@link #MAX_BYTES} + 1 bytes; não fecha o stream. */
    public static Scenario read(InputStream in) throws ScenarioFormatException {
        byte[] data;
        try {
            data = in.readNBytes(MAX_BYTES + 1);
        } catch (IOException e) {
            throw new ScenarioFormatException("Não foi possível ler o cenário.");
        }
        if (data.length > MAX_BYTES) {
            throw new ScenarioFormatException("O arquivo é grande demais: o limite é " + MAX_BYTES / 1024
                    + " KiB.");
        }
        return parseBytes(data);
    }

    public static Scenario parse(String json) throws ScenarioFormatException {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        if (data.length > MAX_BYTES) {
            throw new ScenarioFormatException("O cenário é grande demais: o limite é " + MAX_BYTES / 1024 + " KiB.");
        }
        return parseBytes(data);
    }

    /** Lista de erros em português; vazia se o JSON for um cenário válido. */
    public static List<String> validate(String json) {
        try {
            parse(json);
            return List.of();
        } catch (ScenarioFormatException e) {
            return e.errors();
        }
    }

    private static Scenario parseBytes(byte[] data) throws ScenarioFormatException {
        if (isBlank(data)) {
            throw new ScenarioFormatException("O arquivo está vazio: não há cenário para importar.");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(data);
        } catch (StreamConstraintsException e) {
            throw new ScenarioFormatException("O arquivo excede os limites de segurança do importador"
                    + " (aninhamento, tamanho de texto ou de número).");
        } catch (JsonProcessingException e) {
            throw new ScenarioFormatException(describeSyntaxError(e));
        } catch (IOException e) {
            throw new ScenarioFormatException("Não foi possível ler o cenário.");
        }
        Scenario scenario = new ScenarioTreeReader().read(root);
        List<String> semantic = scenario.validate().stream().map(ValidationError::message).toList();
        if (!semantic.isEmpty()) {
            throw new ScenarioFormatException(semantic);
        }
        return scenario;
    }

    private static String describeSyntaxError(JsonProcessingException e) {
        JsonLocation loc = e.getLocation();
        String where = loc == null || loc.getLineNr() < 0 ? ""
                : " na linha " + loc.getLineNr() + ", coluna " + loc.getColumnNr();
        String original = e.getOriginalMessage() == null ? "" : e.getOriginalMessage();
        if (original.startsWith("Duplicate field")) {
            return "Campo repetido no mesmo objeto JSON" + where + ".";
        }
        if (original.toLowerCase(java.util.Locale.ROOT).contains("trailing token")) {
            return "Há conteúdo extra depois do fim do cenário" + where + ".";
        }
        return "JSON inválido" + where + ": verifique vírgulas, aspas, chaves e colchetes.";
    }

    private static boolean isBlank(byte[] data) {
        int i = 0;
        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            i = 3;
        }
        for (; i < data.length; i++) {
            byte b = data[i];
            if (b != ' ' && b != '\n' && b != '\r' && b != '\t') {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ escrita

    /** JSON formatado. Recusa cenários inválidos para que o arquivo exportado sempre possa ser reimportado. */
    public static String toJson(Scenario scenario) throws ScenarioFormatException {
        List<String> errors = scenario.validate().stream().map(ValidationError::message).toList();
        if (!errors.isEmpty()) {
            throw new ScenarioFormatException(errors);
        }
        ObjectNode root = MAPPER.createObjectNode();
        root.put("version", scenario.version());
        root.put("name", scenario.name());
        ArrayNode nodes = root.putArray("nodes");
        for (var n : scenario.topology().nodes()) {
            ObjectNode o = nodes.addObject();
            o.put("id", n.id());
            o.put("name", n.name());
            o.put("type", n.type().name());
            putCoordinate(o, "x", n.x());
            putCoordinate(o, "y", n.y());
            o.put("available", n.available());
            o.put("responseDelayMs", n.responseDelayMs());
        }
        ArrayNode links = root.putArray("links");
        for (var l : scenario.topology().links()) {
            ObjectNode o = links.addObject();
            o.put("from", l.fromId());
            o.put("to", l.toId());
            o.put("latencyMs", l.latencyMs());
        }
        var r = scenario.request();
        ObjectNode req = root.putObject("request");
        req.put("clientId", r.clientId());
        req.put("hostname", r.hostname());
        req.put("primaryResolverId", r.primaryResolverId());
        if (r.secondaryResolverId() != null) {
            req.put("secondaryResolverId", r.secondaryResolverId());
        }
        req.put("serverId", r.serverId());
        req.put("dnsTimeoutMs", r.dnsTimeoutMs());
        try {
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
        } catch (JsonProcessingException e) {
            throw new ScenarioFormatException("Não foi possível gerar o JSON do cenário.");
        }
    }

    /** Grava via arquivo temporário + move, para não deixar arquivo pela metade. */
    public static void write(Scenario scenario, Path file) throws ScenarioFormatException {
        String json = toJson(scenario);
        Path target = file.toAbsolutePath();
        Path dir = target.getParent();
        String shown = target.getFileName().toString();
        Path tmp = null;
        try {
            tmp = Files.createTempFile(dir, ".packetstage-", ".tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new ScenarioFormatException("Não foi possível salvar o arquivo \"" + shown + "\".");
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // o temporário já foi movido ou não pode ser removido; não afeta o arquivo final
                }
            }
        }
    }

    private static void putCoordinate(ObjectNode o, String field, double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) {
            o.put(field, (long) v);
        } else {
            o.put(field, v);
        }
    }
}
