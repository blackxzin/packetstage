package io.github.blackxzin.packetstage.engine;

/**
 * Erro de validação de cenário.
 *
 * @param path    campo afetado no formato JSON (ex.: {@code links[2].latencyMs}), útil para destacar o campo na UI
 * @param message frase completa em português, já citando o campo/ID
 */
public record ValidationError(String path, String message) {

    @Override
    public String toString() {
        return message;
    }
}
