package io.github.blackxzin.packetstage.engine;

/** Tipo de dispositivo simulado. */
public enum NodeType {
    CLIENT("Cliente"),
    DNS_RESOLVER("Resolvedor DNS"),
    HTTP_SERVER("Servidor HTTP");

    private final String label;

    NodeType(String label) {
        this.label = label;
    }

    /** Nome do tipo em português, para a interface. */
    public String label() {
        return label;
    }
}
