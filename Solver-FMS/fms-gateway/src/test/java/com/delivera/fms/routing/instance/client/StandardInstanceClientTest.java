package com.delivera.fms.routing.instance.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.reactive.function.client.WebClient;

import com.delivera.fms.routing.config.EngineProperties;
import com.delivera.fms.routing.config.HealthCacheProperties;
import com.delivera.fms.routing.config.SolverValidationException;
import com.delivera.fms.routing.dto.ParameterType;
import com.delivera.fms.routing.dto.RoutingResponse;
import com.delivera.fms.routing.dto.TypeSolver;
import com.delivera.fms.routing.dto.ValidationIssue;
import com.delivera.fms.routing.instance.calculator.DistanceMatrixCalculator;
import com.delivera.fms.routing.instance.mapper.StandardInstanceMapper;
import com.delivera.fms.routing.instance.parser.StandardInstanceParser;
import com.delivera.fms.routing.service.EngineDispatcher;
import com.delivera.fms.routing.service.HealthStatusCache;
import com.delivera.fms.routing.service.SolverRegistry;
import com.delivera.fms.routing.service.SolverValidator;

/** Una instancia guardada pasa por las mismas comprobaciones que /solve antes de llegar al motor. */
class StandardInstanceClientTest {

    private static final Path P01 = Path.of("../instances-MD-CVRP-JSON/p01.json");

    private final EngineDispatcher dispatcher = mock(EngineDispatcher.class);

    private StandardInstanceClient client;

    @BeforeEach
    void setUp() {
        EngineProperties.Engine genetic = new EngineProperties.Engine();
        genetic.setUrl("http://localhost:1");
        genetic.setParameters(List.of(
                parameter("populationSize", ParameterType.INTEGER, 10.0, 2000.0),
                parameter("crossoverProbability", ParameterType.DECIMAL, 0.0, 1.0)));
        EngineProperties properties = new EngineProperties();
        properties.setEngines(Map.of(TypeSolver.GENETIC, genetic));
        SolverRegistry registry = new SolverRegistry(properties, WebClient.builder(),
                new HealthStatusCache(new HealthCacheProperties()));

        client = new StandardInstanceClient(new StandardInstanceParser(), new StandardInstanceMapper(),
                new DistanceMatrixCalculator(), dispatcher, new SolverValidator(registry, dispatcher));
    }

    @Test
    void everyBadParameterIsReportedAndTheEngineIsNotCalled() {
        SolverValidationException rejection = catchThrowableOfType(
                () -> client.sendInstance(P01, TypeSolver.GENETIC,
                        Map.of("populationSize", 5, "crossoverProbability", 2.0)),
                SolverValidationException.class);

        assertThat(rejection.report().errors()).extracting(ValidationIssue::code).containsExactly(
                ValidationIssue.PARAMETER_OUT_OF_RANGE, ValidationIssue.PARAMETER_OUT_OF_RANGE);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void customerAboveEveryVehicleIsRejected(@TempDir Path directory) throws IOException {
        // p01 con camiones de 5: varios clientes piden mas.
        Path tiny = directory.resolve("tiny.json");
        Files.writeString(tiny, Files.readString(P01)
                .replaceAll("\"vehicle_capacity\": \\d+", "\"vehicle_capacity\": 5"));

        SolverValidationException rejection = catchThrowableOfType(
                () -> client.sendInstance(tiny, TypeSolver.GENETIC, Map.of()),
                SolverValidationException.class);

        assertThat(rejection.report().errors()).extracting(ValidationIssue::code)
                .contains(ValidationIssue.CUSTOMER_DEMAND_EXCEEDS_CAPACITY);
        verifyNoInteractions(dispatcher);
    }

    @Test
    void validInstanceIsDispatched() throws IOException {
        RoutingResponse solution = mock(RoutingResponse.class);
        when(dispatcher.dispatch(any())).thenReturn(solution);

        assertThat(client.sendInstance(P01, TypeSolver.GENETIC, Map.of("populationSize", 20))).isSameAs(solution);

        verify(dispatcher).dispatch(any());
    }

    private static EngineProperties.Parameter parameter(String name, ParameterType type, Double min, Double max) {
        EngineProperties.Parameter parameter = new EngineProperties.Parameter();
        parameter.setName(name);
        parameter.setDescription(name);
        parameter.setType(type);
        parameter.setMin(min);
        parameter.setMax(max);
        return parameter;
    }
}
