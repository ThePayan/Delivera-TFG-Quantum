package com.delivera.data.fms.dto.solver.validation;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A problem found while checking whether a solver can solve a problem")
public record ValidationIssue(
        @Schema(description = "Stable, machine-readable code of the problem", example = "PARAMETER_OUT_OF_RANGE")
        String code,

        @Schema(description = "Human-readable explanation",
                example = "Parameter 'populationSize' of solver GENETIC is 5 but minimum is 10")
        String message
) {
}
