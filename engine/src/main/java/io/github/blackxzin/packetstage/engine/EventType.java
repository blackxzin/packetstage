package io.github.blackxzin.packetstage.engine;

/** Tipos de evento registrados na linha do tempo. */
public enum EventType {
    REQUEST_STARTED("Início da requisição"),
    MESSAGE_SENT("Envio de mensagem"),
    MESSAGE_ARRIVED("Chegada de mensagem"),
    DNS_RESPONSE("Resposta DNS"),
    TIMEOUT_EXPIRED("Timeout expirado"),
    SECONDARY_QUERY_STARTED("Consulta ao DNS secundário"),
    HTTP_RESPONSE("Resposta HTTP"),
    LATE_RESPONSE_IGNORED("Resposta tardia ignorada"),
    TIMEOUT_IGNORED("Timeout antigo ignorado"),
    MESSAGE_DROPPED("Mensagem descartada"),
    REQUEST_FAILED("Falha na requisição");

    private final String label;

    EventType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
