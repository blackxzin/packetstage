package io.github.blackxzin.packetstage.engine;

/** Resultado final (ou atual) da requisição. */
public enum RequestOutcome {
    NOT_STARTED("Não iniciada"),
    IN_PROGRESS("Em andamento"),
    SUCCESS("Sucesso (HTTP 200)"),
    DNS_FAILED("Falha: DNS não resolveu"),
    NO_RESPONSE("Falha: sem resposta HTTP");

    private final String label;

    RequestOutcome(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
