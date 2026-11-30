package io.github.blackxzin.packetstage.engine;

public enum MessageKind {
    DNS_QUERY("Consulta DNS"),
    DNS_RESPONSE("Resposta DNS"),
    HTTP_REQUEST("Requisição HTTP"),
    HTTP_RESPONSE("Resposta HTTP");

    private final String label;

    MessageKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
