package io.github.blackxzin.packetstage.engine;

import java.util.List;
import java.util.Objects;

/** Cenário completo (versão do formato, topologia e requisição). Imutável. */
public record Scenario(int version, String name, Topology topology, RequestSpec request) {

    /** Única versão de formato aceita por esta versão do PacketStage. */
    public static final int CURRENT_VERSION = 1;

    public Scenario {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(topology, "topology");
        Objects.requireNonNull(request, "request");
    }

    public static Scenario of(String name, Topology topology, RequestSpec request) {
        return new Scenario(CURRENT_VERSION, name, topology, request);
    }

    public Scenario withName(String v) {
        return new Scenario(version, v, topology, request);
    }

    public Scenario withTopology(Topology v) {
        return new Scenario(version, name, v, request);
    }

    public Scenario withRequest(RequestSpec v) {
        return new Scenario(version, name, topology, v);
    }

    /** Lista de erros (vazia se o cenário for válido). */
    public List<ValidationError> validate() {
        return ScenarioValidator.validate(this);
    }
}
