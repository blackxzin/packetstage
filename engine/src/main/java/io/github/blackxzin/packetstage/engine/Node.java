package io.github.blackxzin.packetstage.engine;

import java.util.Objects;

/**
 * Dispositivo da topologia. Imutável: os métodos {@code withX} devolvem uma cópia.
 *
 * @param id              identificador único (usado nos links e na requisição)
 * @param name            nome exibido
 * @param type            tipo do dispositivo
 * @param x               posição horizontal no canvas
 * @param y               posição vertical no canvas
 * @param available       {@code false} = recebe mensagens mas nunca responde
 * @param responseDelayMs tempo de processamento antes de responder (resolvedor/servidor)
 */
public record Node(String id, String name, NodeType type, double x, double y,
                   boolean available, long responseDelayMs) {

    public Node {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
    }

    /** Nó disponível, com resposta instantânea. */
    public static Node of(String id, String name, NodeType type, double x, double y) {
        return new Node(id, name, type, x, y, true, 0);
    }

    public Node withName(String newName) {
        return new Node(id, newName, type, x, y, available, responseDelayMs);
    }

    public Node withType(NodeType newType) {
        return new Node(id, name, newType, x, y, available, responseDelayMs);
    }

    public Node withPosition(double newX, double newY) {
        return new Node(id, name, type, newX, newY, available, responseDelayMs);
    }

    public Node withAvailable(boolean newAvailable) {
        return new Node(id, name, type, x, y, newAvailable, responseDelayMs);
    }

    public Node withResponseDelayMs(long newDelayMs) {
        return new Node(id, name, type, x, y, available, newDelayMs);
    }

    /** Ex.: "DNS Principal (Resolvedor DNS)". */
    public String label() {
        return name + " (" + type.label() + ")";
    }
}
