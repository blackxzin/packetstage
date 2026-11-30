package io.github.blackxzin.packetstage.scenario;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.blackxzin.packetstage.engine.Link;
import io.github.blackxzin.packetstage.engine.Node;
import io.github.blackxzin.packetstage.engine.NodeType;
import io.github.blackxzin.packetstage.engine.RequestSpec;
import io.github.blackxzin.packetstage.engine.Scenario;
import io.github.blackxzin.packetstage.engine.ScenarioValidator;
import io.github.blackxzin.packetstage.engine.Topology;

import java.util.ArrayList;
import java.util.List;

/**
 * Converte a árvore JSON em {@link Scenario}, acumulando erros de estrutura e de tipo em português.
 * Campos desconhecidos são ignorados (compatibilidade futura). Regras semânticas ficam no
 * {@link ScenarioValidator} do engine.
 */
final class ScenarioTreeReader {

    static final int MAX_TEXT = 200;

    private final List<String> errors = new ArrayList<>();

    Scenario read(JsonNode root) throws ScenarioFormatException {
        if (root == null || !root.isObject()) {
            throw new ScenarioFormatException("O arquivo não contém um objeto JSON de cenário (esperado { ... }).");
        }
        readVersion(root);
        String name = text(root, "name", "name", "Cenário sem nome");
        List<Node> nodes = readNodes(root);
        List<Link> links = readLinks(root);
        RequestSpec request = readRequest(root);
        if (!errors.isEmpty()) {
            throw new ScenarioFormatException(errors);
        }
        return new Scenario(Scenario.CURRENT_VERSION, name, new Topology(nodes, links), request);
    }

    private void readVersion(JsonNode root) throws ScenarioFormatException {
        JsonNode v = root.get("version");
        if (v == null || v.isNull()) {
            throw new ScenarioFormatException("Campo obrigatório ausente: version. Esta versão do PacketStage lê"
                    + " cenários da versão " + Scenario.CURRENT_VERSION + ".");
        }
        if (!v.isIntegralNumber() || !v.canConvertToInt()) {
            throw new ScenarioFormatException("Versão inválida em version: " + shown(v) + ". Use o número "
                    + Scenario.CURRENT_VERSION + ".");
        }
        if (v.intValue() != Scenario.CURRENT_VERSION) {
            throw new ScenarioFormatException("Versão do cenário incompatível: " + v.intValue()
                    + ". Esta versão do PacketStage lê apenas a versão " + Scenario.CURRENT_VERSION + ".");
        }
    }

    private List<Node> readNodes(JsonNode root) {
        List<Node> out = new ArrayList<>();
        JsonNode arr = array(root, "nodes", ScenarioValidator.MAX_NODES);
        if (arr == null) {
            return out;
        }
        for (int i = 0; i < arr.size(); i++) {
            String p = "nodes[" + i + "]";
            JsonNode n = arr.get(i);
            if (!n.isObject()) {
                errors.add("O item " + p + " deve ser um objeto { ... }.");
                continue;
            }
            int before = errors.size();
            String id = text(n, "id", p + ".id", null);
            String name = text(n, "name", p + ".name", null);
            NodeType type = nodeType(n, p + ".type", id);
            double x = number(n, "x", p + ".x");
            double y = number(n, "y", p + ".y");
            boolean available = bool(n, "available", p + ".available");
            long delay = time(n, "responseDelayMs", p + ".responseDelayMs", 0L);
            if (errors.size() == before) {
                out.add(new Node(id, name, type, x, y, available, delay));
            }
        }
        return out;
    }

    private List<Link> readLinks(JsonNode root) {
        List<Link> out = new ArrayList<>();
        JsonNode arr = array(root, "links", ScenarioValidator.MAX_LINKS);
        if (arr == null) {
            return out;
        }
        for (int i = 0; i < arr.size(); i++) {
            String p = "links[" + i + "]";
            JsonNode l = arr.get(i);
            if (!l.isObject()) {
                errors.add("O item " + p + " deve ser um objeto { ... }.");
                continue;
            }
            int before = errors.size();
            String from = text(l, "from", p + ".from", null);
            String to = text(l, "to", p + ".to", null);
            long latency = time(l, "latencyMs", p + ".latencyMs", null);
            if (errors.size() == before) {
                out.add(new Link(from, to, latency));
            }
        }
        return out;
    }

    private RequestSpec readRequest(JsonNode root) {
        JsonNode r = root.get("request");
        if (r == null || r.isNull()) {
            errors.add("Campo obrigatório ausente: request.");
            return null;
        }
        if (!r.isObject()) {
            errors.add("O campo request deve ser um objeto { ... }.");
            return null;
        }
        int before = errors.size();
        String client = text(r, "clientId", "request.clientId", null);
        String host = text(r, "hostname", "request.hostname", null);
        String primary = text(r, "primaryResolverId", "request.primaryResolverId", null);
        String secondary = optionalText(r, "secondaryResolverId", "request.secondaryResolverId");
        String server = text(r, "serverId", "request.serverId", null);
        long timeout = time(r, "dnsTimeoutMs", "request.dnsTimeoutMs", null);
        if (errors.size() != before) {
            return null;
        }
        return new RequestSpec(client, host, primary, secondary, server, timeout);
    }

    // ------------------------------------------------------------------ campos

    private JsonNode array(JsonNode root, String field, int max) {
        JsonNode a = root.get(field);
        if (a == null || a.isNull()) {
            errors.add("Campo obrigatório ausente: " + field + ".");
            return null;
        }
        if (!a.isArray()) {
            errors.add("O campo " + field + " deve ser uma lista [ ... ].");
            return null;
        }
        if (a.size() > max) {
            errors.add("O campo " + field + " tem " + a.size() + " itens; o máximo é " + max + ".");
            return null;
        }
        return a;
    }

    private String text(JsonNode obj, String field, String path, String defaultValue) {
        JsonNode v = obj.get(field);
        if (v == null || v.isNull()) {
            if (defaultValue == null) {
                errors.add("Campo obrigatório ausente: " + path + ".");
            }
            return defaultValue;
        }
        return checkText(v, path);
    }

    private String optionalText(JsonNode obj, String field, String path) {
        JsonNode v = obj.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = checkText(v, path);
        return s == null || s.isBlank() ? null : s;
    }

    private String checkText(JsonNode v, String path) {
        if (!v.isTextual()) {
            errors.add("O campo " + path + " deve ser texto entre aspas (recebido: " + shown(v) + ").");
            return null;
        }
        String s = v.textValue();
        if (s.length() > MAX_TEXT) {
            errors.add("O campo " + path + " é longo demais: máximo de " + MAX_TEXT + " caracteres.");
            return null;
        }
        return s;
    }

    private NodeType nodeType(JsonNode n, String path, String id) {
        String t = text(n, "type", path, null);
        if (t == null) {
            return null;
        }
        try {
            return NodeType.valueOf(t);
        } catch (IllegalArgumentException e) {
            errors.add("Tipo de nó desconhecido em " + path + (id == null ? "" : " (nó \"" + id + "\")") + ": \""
                    + t + "\". Use CLIENT, DNS_RESOLVER ou HTTP_SERVER.");
            return null;
        }
    }

    private double number(JsonNode obj, String field, String path) {
        JsonNode v = obj.get(field);
        if (v == null || v.isNull()) {
            return 0;
        }
        if (!v.isNumber() || !Double.isFinite(v.doubleValue())) {
            errors.add("O campo " + path + " deve ser um número (recebido: " + shown(v) + ").");
            return 0;
        }
        return v.doubleValue();
    }

    private boolean bool(JsonNode obj, String field, String path) {
        JsonNode v = obj.get(field);
        if (v == null || v.isNull()) {
            return true;
        }
        if (!v.isBoolean()) {
            errors.add("O campo " + path + " deve ser true ou false (recebido: " + shown(v) + ").");
            return true;
        }
        return v.booleanValue();
    }

    /** Inteiro de milissegundos; faixa (≥ 0, ≤ 24 h, timeout > 0) é verificada pelo validador do engine. */
    private long time(JsonNode obj, String field, String path, Long defaultValue) {
        JsonNode v = obj.get(field);
        if (v == null || v.isNull()) {
            if (defaultValue == null) {
                errors.add("Campo obrigatório ausente: " + path + ".");
                return 0;
            }
            return defaultValue;
        }
        if (v.isIntegralNumber() && v.canConvertToLong()) {
            return v.longValue();
        }
        if (v.isIntegralNumber()) {
            errors.add("Valor de tempo inválido em " + path + ": " + shown(v) + ". O máximo é "
                    + ScenarioValidator.MAX_TIME_MS + " ms (24 h).");
        } else {
            errors.add("Valor de tempo inválido em " + path + ": " + shown(v)
                    + ". Use um número inteiro de milissegundos.");
        }
        return 0;
    }

    private static String shown(JsonNode v) {
        String s = v.isTextual() ? "\"" + v.textValue() + "\"" : v.isContainerNode() ? (v.isArray() ? "lista" : "objeto")
                : v.asText();
        return s.length() > 40 ? s.substring(0, 37) + "..." : s;
    }
}
