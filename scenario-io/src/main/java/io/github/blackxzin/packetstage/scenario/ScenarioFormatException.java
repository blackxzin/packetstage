package io.github.blackxzin.packetstage.scenario;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Cenário JSON ilegível ou inválido. {@link #getMessage()} já vem pronto para exibir ao usuário
 * (português, sem detalhes internos). Não carrega a exceção do parser como causa.
 */
public class ScenarioFormatException extends Exception {

    private final List<String> errors;

    public ScenarioFormatException(List<String> errors) {
        super(format(errors), null, false, false);
        this.errors = List.copyOf(errors);
    }

    public ScenarioFormatException(String error) {
        this(List.of(error));
    }

    /** Uma frase por problema encontrado. */
    public List<String> errors() {
        return errors;
    }

    private static String format(List<String> errors) {
        return "Cenário inválido:\n" + errors.stream().map(e -> "- " + e).collect(Collectors.joining("\n"));
    }
}
