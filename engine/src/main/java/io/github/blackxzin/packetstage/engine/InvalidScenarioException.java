package io.github.blackxzin.packetstage.engine;

import java.util.List;
import java.util.stream.Collectors;

/** Lançada quando um cenário inválido é usado para simular. */
public class InvalidScenarioException extends IllegalArgumentException {

    private final transient List<ValidationError> errors;

    public InvalidScenarioException(List<ValidationError> errors) {
        super("Cenário inválido:\n" + errors.stream().map(e -> "- " + e.message()).collect(Collectors.joining("\n")));
        this.errors = List.copyOf(errors);
    }

    public List<ValidationError> errors() {
        return errors;
    }
}
