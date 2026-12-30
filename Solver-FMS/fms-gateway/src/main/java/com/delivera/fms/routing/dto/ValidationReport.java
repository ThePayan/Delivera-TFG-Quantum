package com.delivera.fms.routing.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/**
 * Respuesta a "puede este solver resolver este problema con estos parametros?".
 * Los errores impiden ejecutarlo; los avisos no.
 */
@Schema(description = "Whether a solver can solve a problem with the given parameters, and why")
public record ValidationReport(
        @Schema(description = "Solver the problem was checked against", example = "GENETIC")
        TypeSolver solverType,

        @Schema(description = "True when there are no errors: the solver can run the problem")
        boolean solvable,

        @ArraySchema(arraySchema = @Schema(description = "Problems that prevent running the solver"),
                schema = @Schema(implementation = ValidationIssue.class))
        List<ValidationIssue> errors,

        @ArraySchema(arraySchema = @Schema(description = "Problems that do not prevent running it but are worth knowing"),
                schema = @Schema(implementation = ValidationIssue.class))
        List<ValidationIssue> warnings,

        @Schema(description = "The engine's own analysis, untouched, when it offers one and it was requested; "
                + "otherwise null. Today only QISKIT and DWAVE offer one", nullable = true)
        Map<String, Object> engine
) {

    public static ValidationReport of(TypeSolver solverType, List<ValidationIssue> errors,
                                      List<ValidationIssue> warnings, Map<String, Object> engine) {
        return new ValidationReport(solverType, errors.isEmpty(), List.copyOf(errors), List.copyOf(warnings), engine);
    }
}
