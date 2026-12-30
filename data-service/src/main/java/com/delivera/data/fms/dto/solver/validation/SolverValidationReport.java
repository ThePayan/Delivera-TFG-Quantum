package com.delivera.data.fms.dto.solver.validation;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Informe del FMS gateway sobre si un solver puede resolver un problema (DI-20).
 * Llega como cuerpo del 422 de /solve y como respuesta de /validate, y se reenvia
 * tal cual al frontend.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Whether the solver can solve the problem with those parameters, and why not")
public record SolverValidationReport(
        @Schema(description = "Solver that was checked", example = "GENETIC")
        String solverType,

        @Schema(description = "True when there are no errors")
        boolean solvable,

        @ArraySchema(schema = @Schema(description = "Reasons the solver cannot solve the problem"))
        List<ValidationIssue> errors,

        @ArraySchema(schema = @Schema(description = "It can be solved, but worth knowing"))
        List<ValidationIssue> warnings,

        @Schema(description = "The engine's own analysis, untouched (QISKIT and DWAVE: quantum " +
                "viability filter); null when the solver has none or it was not asked")
        Map<String, Object> engine
) {
}
