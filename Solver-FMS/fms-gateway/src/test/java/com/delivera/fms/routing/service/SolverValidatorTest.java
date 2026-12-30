package com.delivera.fms.routing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import com.delivera.fms.routing.config.EngineProperties;
import com.delivera.fms.routing.config.HealthCacheProperties;
import com.delivera.fms.routing.config.SolverValidationException;
import com.delivera.fms.routing.dto.CustomerDto;
import com.delivera.fms.routing.dto.DepotDto;
import com.delivera.fms.routing.dto.ParameterType;
import com.delivera.fms.routing.dto.RoutingRequest;
import com.delivera.fms.routing.dto.TypeSolver;
import com.delivera.fms.routing.dto.ValidationIssue;
import com.delivera.fms.routing.dto.ValidationReport;
import com.delivera.fms.routing.dto.VehicleDto;
import com.sun.net.httpserver.HttpServer;

/** Validacion previa de un problema contra un motor HTTP falso. */
class SolverValidatorTest {

    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private volatile int analyzeStatus = 200;
    private volatile String analyzeBody = "{\"analysis\":{\"is_viable\":true}}";
    private volatile int healthStatus = 200;
    private HttpServer server;
    private SolverValidator validator;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/custom/analyze", exchange -> {
            bodies.put("/custom/analyze", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = analyzeBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(analyzeStatus, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.createContext("/actuator/health", exchange -> {
            byte[] body = "{\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(healthStatus, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.createContext("/", exchange -> {
            bodies.put(exchange.getRequestURI().getPath(), "");
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();

        String url = "http://localhost:" + server.getAddress().getPort();
        EngineProperties.Engine withAnalysis = new EngineProperties.Engine();
        withAnalysis.setUrl(url);
        withAnalysis.setAnalyzePath("/custom/analyze");
        EngineProperties.Parameter limit = new EngineProperties.Parameter();
        limit.setName("limit");
        limit.setDescription("limit");
        limit.setType(ParameterType.INTEGER);
        limit.setMax(10.0);
        withAnalysis.setParameters(List.of(limit));
        EngineProperties.Engine plain = new EngineProperties.Engine();
        plain.setUrl(url);

        EngineProperties properties = new EngineProperties();
        properties.setEngines(Map.of(TypeSolver.HGS, withAnalysis, TypeSolver.GREEDY, plain));
        SolverRegistry registry = new SolverRegistry(properties, WebClient.builder(),
                new HealthStatusCache(new HealthCacheProperties()));
        validator = new SolverValidator(registry, new EngineDispatcher(registry));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void customerAboveTheLargestVehicleIsAnError() {
        ValidationReport report = validator.validate(
                request(TypeSolver.GREEDY, vehicles(100, 80), customers(10, 120), null), true);

        assertThat(report.solvable()).isFalse();
        assertThat(codes(report.errors())).containsExactly(ValidationIssue.CUSTOMER_DEMAND_EXCEEDS_CAPACITY);
        assertThat(report.errors().get(0).message()).contains("C2").contains("100");
    }

    @Test
    void demandAboveTheFleetIsOnlyAWarning() {
        ValidationReport report = validator.validate(
                request(TypeSolver.GREEDY, vehicles(50, 50), customers(40, 40, 40), null), true);

        assertThat(report.solvable()).isTrue();
        assertThat(codes(report.warnings())).containsExactly(ValidationIssue.FLEET_CAPACITY_EXCEEDED);
        assertThat(report.warnings().get(0).message()).contains("120").contains("100");
    }

    @Test
    void withoutVehiclesCapacityIsNotChecked() {
        for (List<VehicleDto> fleet : new ArrayList<List<VehicleDto>>(java.util.Arrays.asList(null, List.of()))) {
            ValidationReport report = validator.validate(
                    request(TypeSolver.GREEDY, fleet, customers(500), null), true);

            assertThat(report.errors()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }
    }

    @Test
    void largeDemandsDoNotOverflow() {
        int max = Integer.MAX_VALUE;
        ValidationReport report = validator.validate(
                request(TypeSolver.GREEDY, vehicles(max, max), customers(max, max, max), null), true);

        assertThat(report.errors()).isEmpty();
        assertThat(codes(report.warnings())).containsExactly(ValidationIssue.FLEET_CAPACITY_EXCEEDED);
    }

    @Test
    void parameterIssuesAreIncluded() {
        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), Map.of("limit", 50)), false);

        assertThat(codes(report.errors())).containsExactly(ValidationIssue.PARAMETER_OUT_OF_RANGE);
    }

    @Test
    void engineAnalysisIsMergedAndKept() {
        analyzeBody = """
                {"analysis":{"is_viable":false},
                 "warnings":[{"code":"QUANTUM_NOT_VIABLE","message":"m"}]}""";

        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(report.solvable()).isTrue();
        assertThat(codes(report.warnings())).contains("QUANTUM_NOT_VIABLE");
        assertThat(report.engine()).containsKey("analysis");
        @SuppressWarnings("unchecked")
        Map<String, Object> analysis = (Map<String, Object>) report.engine().get("analysis");
        assertThat(analysis).containsEntry("is_viable", false);
    }

    @Test
    void malformedEngineIssuesAreIgnored() {
        analyzeBody = """
                {"warnings":"nope","errors":[42,{"code":"X"}]}""";

        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(report.engine()).containsKey("warnings");
    }

    @Test
    void solverWithoutAnalysisIsNotCalled() {
        ValidationReport report = validator.validate(
                request(TypeSolver.GREEDY, vehicles(100), customers(10), null), true);

        assertThat(report.engine()).isNull();
        assertThat(bodies).isEmpty();
    }

    @Test
    void engineAnalysisIsSkippedWhenNotRequested() {
        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), false);

        assertThat(report.engine()).isNull();
        assertThat(bodies).isEmpty();
    }

    @Test
    void failingEngineIsAWarning() {
        analyzeStatus = 500;

        ValidationReport failing = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(failing.solvable()).isTrue();
        assertThat(codes(failing.warnings())).containsExactly(ValidationIssue.ENGINE_ANALYSIS_UNAVAILABLE);

        server.stop(0);
        ValidationReport unreachable = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(unreachable.solvable()).isTrue();
        assertThat(codes(unreachable.warnings())).containsExactly(ValidationIssue.ENGINE_ANALYSIS_UNAVAILABLE);
    }

    @Test
    void downEngineIsAnError() {
        healthStatus = 503;

        ValidationReport report = validator.validate(
                request(TypeSolver.GREEDY, vehicles(100), customers(10), null), true);

        assertThat(report.solvable()).isFalse();
        assertThat(codes(report.errors())).containsExactly(ValidationIssue.ENGINE_UNAVAILABLE);
        assertThat(report.errors().get(0).message()).contains("GREEDY").doesNotContain("http://");
    }

    @Test
    void downEngineIsNotAskedForItsAnalysis() {
        healthStatus = 503;

        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(codes(report.errors())).containsExactly(ValidationIssue.ENGINE_UNAVAILABLE);
        assertThat(report.warnings()).isEmpty();
        assertThat(bodies).doesNotContainKey("/custom/analyze");
    }

    @Test
    void engineHealthIsNotCheckedWhenTheEngineIsNotAsked() {
        // Asi valida /solve antes de ejecutar: si el motor esta caido, falla al resolver.
        healthStatus = 503;

        ValidationReport report = validator.validate(
                request(TypeSolver.GREEDY, vehicles(100), customers(10), null), false);

        assertThat(report.solvable()).isTrue();
        assertThat(report.errors()).isEmpty();
    }

    @Test
    void engineRefusingTheRequestIsAnError() {
        analyzeStatus = 422;

        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(report.solvable()).isFalse();
        assertThat(codes(report.errors())).containsExactly(ValidationIssue.ENGINE_REJECTED_REQUEST);
        assertThat(report.errors().get(0).message()).contains("422").doesNotContain("http://");
    }

    @Test
    void engineFailureMessageDoesNotExposeItsUrl() {
        analyzeStatus = 500;

        ValidationReport report = validator.validate(
                request(TypeSolver.HGS, vehicles(100), customers(10), null), true);

        assertThat(report.warnings().get(0).message()).contains("500").doesNotContain("http://");
    }

    @Test
    void depotWithoutVehiclesLiftsTheCapacityLimit() {
        // Los motores tratan un deposito sin vehiculos como de capacidad ilimitada.
        RoutingRequest request = new RoutingRequest("P",
                List.of(new DepotDto("D1", 0.0, 0.0, 0, null), new DepotDto("D2", 5.0, 5.0, 1, null)),
                List.of(new CustomerDto("C1", 150, 1.0, 1.0, 2, null)),
                vehicles(100),
                new double[3][3],
                TypeSolver.GREEDY,
                null);

        ValidationReport report = validator.validate(request, true);

        assertThat(report.errors()).isEmpty();
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void requireSolvableThrowsTheWholeReport() {
        RoutingRequest request = request(TypeSolver.GREEDY, vehicles(50), customers(60, 70), null);

        assertThatThrownBy(() -> validator.requireSolvable(request))
                .isInstanceOfSatisfying(SolverValidationException.class, ex ->
                        assertThat(ex.report()).isEqualTo(validator.validate(request, false)));
    }

    @Test
    void requireSolvableLetsWarningsThrough() {
        RoutingRequest request = request(TypeSolver.GREEDY, vehicles(50, 50), customers(40, 40, 40), null);

        assertThat(validator.validate(request, false).warnings()).isNotEmpty();
        assertThatCode(() -> validator.requireSolvable(request)).doesNotThrowAnyException();
    }

    private static List<String> codes(List<ValidationIssue> issues) {
        return issues.stream().map(ValidationIssue::code).toList();
    }

    private static List<VehicleDto> vehicles(int... capacities) {
        return IntStream.range(0, capacities.length)
                .mapToObj(i -> new VehicleDto("V" + (i + 1), capacities[i], "D1"))
                .toList();
    }

    private static List<CustomerDto> customers(int... demands) {
        return IntStream.range(0, demands.length)
                .mapToObj(i -> new CustomerDto("C" + (i + 1), demands[i], 1.0, 1.0, i + 1, null))
                .toList();
    }

    private static RoutingRequest request(TypeSolver type, List<VehicleDto> vehicles,
                                          List<CustomerDto> customers, Map<String, Object> parameters) {
        int nodes = customers.size() + 1;
        return new RoutingRequest("P",
                List.of(new DepotDto("D1", 0.0, 0.0, 0, null)),
                customers,
                vehicles,
                new double[nodes][nodes],
                type,
                parameters);
    }
}
