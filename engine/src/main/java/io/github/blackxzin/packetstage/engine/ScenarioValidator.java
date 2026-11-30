package io.github.blackxzin.packetstage.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Validação semântica de cenários, com mensagens em português que citam campo e ID. */
public final class ScenarioValidator {

    /** Limite para qualquer valor de tempo (24 h), evita estouro aritmético. */
    public static final long MAX_TIME_MS = 86_400_000L;
    public static final int MAX_NODES = 500;
    public static final int MAX_LINKS = 2_000;

    private ScenarioValidator() {
    }

    public static List<ValidationError> validate(Scenario scenario) {
        List<ValidationError> errors = new ArrayList<>();
        if (scenario.version() != Scenario.CURRENT_VERSION) {
            errors.add(new ValidationError("version", "Versão do cenário incompatível: " + scenario.version()
                    + ". Esta versão do PacketStage aceita apenas a versão " + Scenario.CURRENT_VERSION + "."));
            return errors;
        }
        Topology t = scenario.topology();
        validateNodes(t, errors);
        validateLinks(t, errors);
        validateRequest(t, scenario.request(), errors);
        return List.copyOf(errors);
    }

    /** @throws InvalidScenarioException se houver erros */
    public static void requireValid(Scenario scenario) {
        List<ValidationError> errors = validate(scenario);
        if (!errors.isEmpty()) {
            throw new InvalidScenarioException(errors);
        }
    }

    private static void validateNodes(Topology t, List<ValidationError> errors) {
        if (t.nodes().size() > MAX_NODES) {
            errors.add(new ValidationError("nodes", "O cenário tem " + t.nodes().size()
                    + " nós; o máximo é " + MAX_NODES + "."));
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < t.nodes().size(); i++) {
            Node n = t.nodes().get(i);
            String p = "nodes[" + i + "]";
            if (n.id().isBlank()) {
                errors.add(new ValidationError(p + ".id", "O nó na posição " + i + " (" + p + ") está sem ID."));
            } else if (!seen.add(n.id())) {
                errors.add(new ValidationError(p + ".id", "ID de nó duplicado: \"" + n.id() + "\" (" + p + ")."));
            }
            if (n.name().isBlank()) {
                errors.add(new ValidationError(p + ".name", "O nó \"" + n.id() + "\" está sem nome (" + p + ".name)."));
            }
            checkTime(errors, p + ".responseDelayMs", "do nó \"" + n.id() + "\"", n.responseDelayMs(), false);
            if (!Double.isFinite(n.x()) || !Double.isFinite(n.y())) {
                errors.add(new ValidationError(p, "Posição inválida no nó \"" + n.id() + "\": x e y devem ser números finitos."));
            }
        }
    }

    private static void validateLinks(Topology t, List<ValidationError> errors) {
        if (t.links().size() > MAX_LINKS) {
            errors.add(new ValidationError("links", "O cenário tem " + t.links().size()
                    + " links; o máximo é " + MAX_LINKS + "."));
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < t.links().size(); i++) {
            Link l = t.links().get(i);
            String p = "links[" + i + "]";
            String desc = "\"" + l.fromId() + "\" → \"" + l.toId() + "\"";
            if (t.node(l.fromId()).isEmpty()) {
                errors.add(new ValidationError(p + ".from", "O link " + desc + " (" + p + ".from) referencia um nó inexistente: \""
                        + l.fromId() + "\"."));
            }
            if (t.node(l.toId()).isEmpty()) {
                errors.add(new ValidationError(p + ".to", "O link " + desc + " (" + p + ".to) referencia um nó inexistente: \""
                        + l.toId() + "\"."));
            }
            if (l.fromId().equals(l.toId())) {
                errors.add(new ValidationError(p, "O link " + desc + " (" + p + ") liga o nó a ele mesmo."));
            }
            if (!seen.add(l.fromId() + "\u0000" + l.toId())) {
                errors.add(new ValidationError(p, "Link duplicado " + desc + " (" + p + ")."));
            }
            checkTime(errors, p + ".latencyMs", "do link " + desc, l.latencyMs(), false);
        }
    }

    private static void validateRequest(Topology t, RequestSpec r, List<ValidationError> errors) {
        checkRef(t, errors, "request.clientId", r.clientId(), NodeType.CLIENT);
        checkRef(t, errors, "request.primaryResolverId", r.primaryResolverId(), NodeType.DNS_RESOLVER);
        if (r.secondaryResolverId() != null) {
            checkRef(t, errors, "request.secondaryResolverId", r.secondaryResolverId(), NodeType.DNS_RESOLVER);
            if (r.secondaryResolverId().equals(r.primaryResolverId())) {
                errors.add(new ValidationError("request.secondaryResolverId",
                        "O resolvedor secundário (request.secondaryResolverId) é o mesmo nó do primário: \""
                                + r.primaryResolverId() + "\"."));
            }
        }
        checkRef(t, errors, "request.serverId", r.serverId(), NodeType.HTTP_SERVER);
        if (r.hostname().isBlank()) {
            errors.add(new ValidationError("request.hostname", "A requisição está sem nome de host (request.hostname)."));
        }
        checkTime(errors, "request.dnsTimeoutMs", "do timeout DNS", r.dnsTimeoutMs(), true);
    }

    private static void checkRef(Topology t, List<ValidationError> errors, String path, String id, NodeType expected) {
        var node = t.node(id);
        if (node.isEmpty()) {
            errors.add(new ValidationError(path, "A requisição referencia um nó inexistente em " + path + ": \"" + id + "\"."));
        } else if (node.get().type() != expected) {
            errors.add(new ValidationError(path, "O nó \"" + id + "\" em " + path + " é do tipo " + node.get().type()
                    + " (" + node.get().type().label() + "), mas deveria ser " + expected + " (" + expected.label() + ")."));
        }
    }

    private static void checkTime(List<ValidationError> errors, String path, String what, long value, boolean positive) {
        if (positive && value <= 0) {
            errors.add(new ValidationError(path, "Valor de tempo inválido " + what + " em " + path + ": " + value
                    + ". Use um número inteiro de milissegundos maior que 0."));
        } else if (value < 0) {
            errors.add(new ValidationError(path, "Valor de tempo inválido " + what + " em " + path + ": " + value
                    + ". Use um número inteiro de milissegundos maior ou igual a 0."));
        } else if (value > MAX_TIME_MS) {
            errors.add(new ValidationError(path, "Valor de tempo inválido " + what + " em " + path + ": " + value
                    + ". O máximo é " + MAX_TIME_MS + " ms (24 h)."));
        }
    }
}
