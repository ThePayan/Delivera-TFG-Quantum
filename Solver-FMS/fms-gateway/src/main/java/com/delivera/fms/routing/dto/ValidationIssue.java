package com.delivera.fms.routing.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Un problema detectado al validar si un solver puede resolver un problema. El
 * codigo es estable y apto para programas; el mensaje es para personas. Los
 * motores pueden aportar codigos propios, por eso el codigo es texto y no enum.
 */
@Schema(description = "A problem found while checking whether a solver can solve a problem")
public record ValidationIssue(
        @Schema(description = "Stable, machine-readable code of the problem", example = "PARAMETER_OUT_OF_RANGE")
        String code,

        @Schema(description = "Human-readable explanation",
                example = "Parameter 'populationSize' of solver GENETIC is 5 but minimum is 10")
        String message
) {

    // Errores: el solver no puede resolver el problema tal como llega.
    public static final String PARAMETER_REQUIRED = "PARAMETER_REQUIRED";
    public static final String PARAMETER_INVALID = "PARAMETER_INVALID";
    public static final String PARAMETER_OUT_OF_RANGE = "PARAMETER_OUT_OF_RANGE";
    public static final String CUSTOMER_DEMAND_EXCEEDS_CAPACITY = "CUSTOMER_DEMAND_EXCEEDS_CAPACITY";
    public static final String ENGINE_REJECTED_REQUEST = "ENGINE_REJECTED_REQUEST";
    public static final String ENGINE_UNAVAILABLE = "ENGINE_UNAVAILABLE";

    // Avisos: se puede resolver, pero conviene saberlo.
    public static final String PARAMETER_UNKNOWN = "PARAMETER_UNKNOWN";
    public static final String FLEET_CAPACITY_EXCEEDED = "FLEET_CAPACITY_EXCEEDED";
    public static final String ENGINE_ANALYSIS_UNAVAILABLE = "ENGINE_ANALYSIS_UNAVAILABLE";
}
