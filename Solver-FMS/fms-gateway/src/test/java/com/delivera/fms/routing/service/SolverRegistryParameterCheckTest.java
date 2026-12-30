package com.delivera.fms.routing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import com.delivera.fms.routing.config.EngineProperties;
import com.delivera.fms.routing.config.HealthCacheProperties;
import com.delivera.fms.routing.dto.ParameterType;
import com.delivera.fms.routing.dto.TypeSolver;
import com.delivera.fms.routing.dto.ValidationIssue;

/** Comprobacion de parametros que recoge todos los problemas en lugar de lanzar el primero. */
class SolverRegistryParameterCheckTest {

    private final SolverRegistry registry = registry(true);

    @Test
    void unknownParameterIsAWarningAndIsDropped() {
        ParameterCheck check = registry.checkParameters(TypeSolver.GENETIC, Map.of("budget", 1, "foo", 3));

        assertThat(check.errors()).isEmpty();
        assertThat(check.warnings()).extracting(ValidationIssue::code)
                .containsExactly(ValidationIssue.PARAMETER_UNKNOWN);
        assertThat(check.warnings().get(0).message()).contains("foo");
        assertThat(check.effective()).doesNotContainKey("foo");
    }

    @Test
    void missingRequiredParameterIsAnError() {
        ParameterCheck check = registry.checkParameters(TypeSolver.GENETIC, Map.of());

        assertThat(check.errors()).extracting(ValidationIssue::code)
                .containsExactly(ValidationIssue.PARAMETER_REQUIRED);
        assertThat(check.errors().get(0).message()).contains("budget");
    }

    @Test
    void nonConvertibleValueIsAnError() {
        ParameterCheck check = registry.checkParameters(TypeSolver.GENETIC,
                Map.of("budget", 1, "populationSize", "many"));

        assertThat(check.errors()).extracting(ValidationIssue::code)
                .containsExactly(ValidationIssue.PARAMETER_INVALID);
        assertThat(check.effective()).doesNotContainKey("populationSize");
    }

    @Test
    void outOfRangeValueIsAnError() {
        ParameterCheck check = registry.checkParameters(TypeSolver.GENETIC,
                Map.of("budget", 1, "populationSize", 5));

        assertThat(check.errors()).extracting(ValidationIssue::code)
                .containsExactly(ValidationIssue.PARAMETER_OUT_OF_RANGE);
        assertThat(check.errors().get(0).message()).contains("minimum is 10");
    }

    @Test
    void everyBadParameterIsReportedAtOnce() {
        ParameterCheck check = registry.checkParameters(TypeSolver.GENETIC,
                Map.of("populationSize", 5, "crossoverProbability", 2.0));

        assertThat(check.errors()).extracting(ValidationIssue::code).containsExactly(
                ValidationIssue.PARAMETER_OUT_OF_RANGE,
                ValidationIssue.PARAMETER_OUT_OF_RANGE,
                ValidationIssue.PARAMETER_REQUIRED);
    }

    @Test
    void nullOrEmptyParametersOnlyFillDefaults() {
        SolverRegistry withoutRequired = registry(false);

        for (Map<String, Object> requested : new Map[] {null, Map.of()}) {
            ParameterCheck check = withoutRequired.checkParameters(TypeSolver.GENETIC, requested);

            assertThat(check.errors()).isEmpty();
            assertThat(check.warnings()).isEmpty();
            assertThat(check.effective()).containsExactly(
                    Map.entry("populationSize", 150L), Map.entry("crossoverProbability", 0.9));
        }
    }

    @Test
    void resolveParametersStillThrowsTheFirstError() {
        assertThatThrownBy(() -> registry.resolveParameters(TypeSolver.GENETIC,
                Map.of("budget", 1, "populationSize", 5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("minimum is 10");
    }

    @Test
    void valueOutsideTheDeclaredListIsAnError() {
        ParameterCheck check = strategyRegistry().checkParameters(TypeSolver.HGS, Map.of("vehicleStrategy", "nope"));

        assertThat(check.errors()).extracting(ValidationIssue::code)
                .containsExactly(ValidationIssue.PARAMETER_INVALID);
        assertThat(check.errors().get(0).message()).contains("vehicleStrategy", "nope", "load, hybrid");
        assertThat(check.effective()).doesNotContainKey("vehicleStrategy");
    }

    @Test
    void valueInTheDeclaredListIsAccepted() {
        ParameterCheck check = strategyRegistry().checkParameters(TypeSolver.HGS, Map.of("vehicleStrategy", "load"));

        assertThat(check.errors()).isEmpty();
        assertThat(check.effective()).containsEntry("vehicleStrategy", "load");
    }

    private static SolverRegistry strategyRegistry() {
        EngineProperties.Parameter strategy =
                parameter("vehicleStrategy", ParameterType.ENUM, "hybrid", null, null, false);
        strategy.setValues(List.of("load", "hybrid"));
        EngineProperties.Engine hgs = new EngineProperties.Engine();
        hgs.setUrl("http://localhost:1");
        hgs.setParameters(List.of(strategy));

        EngineProperties properties = new EngineProperties();
        properties.setEngines(new HashMap<>(Map.of(TypeSolver.HGS, hgs)));
        return new SolverRegistry(properties, WebClient.builder(), new HealthStatusCache(new HealthCacheProperties()));
    }

    private static SolverRegistry registry(boolean withRequiredBudget) {
        EngineProperties.Engine genetic = new EngineProperties.Engine();
        genetic.setUrl("http://localhost:1");
        List<EngineProperties.Parameter> parameters = new java.util.ArrayList<>(List.of(
                parameter("populationSize", ParameterType.INTEGER, 150, 10.0, 2000.0, false),
                parameter("crossoverProbability", ParameterType.DECIMAL, 0.9, 0.0, 1.0, false),
                parameter("seed", ParameterType.INTEGER, null, null, null, false)));
        if (withRequiredBudget) {
            parameters.add(parameter("budget", ParameterType.INTEGER, null, null, null, true));
        }
        genetic.setParameters(parameters);

        EngineProperties properties = new EngineProperties();
        properties.setEngines(new HashMap<>(Map.of(TypeSolver.GENETIC, genetic)));
        return new SolverRegistry(properties, WebClient.builder(), new HealthStatusCache(new HealthCacheProperties()));
    }

    private static EngineProperties.Parameter parameter(String name, ParameterType type, Object defaultValue,
                                                        Double min, Double max, boolean required) {
        EngineProperties.Parameter parameter = new EngineProperties.Parameter();
        parameter.setName(name);
        parameter.setDescription(name);
        parameter.setType(type);
        parameter.setDefaultValue(defaultValue);
        parameter.setMin(min);
        parameter.setMax(max);
        parameter.setRequired(required);
        return parameter;
    }
}
