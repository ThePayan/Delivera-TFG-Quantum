package com.delivera.data.fms.service.solver;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;

class RoutingRequestBuilderTest {

    private RoutingRequestBuilder builder;

    private RoutingContext context;

    @BeforeEach
    void setup() {

        builder = new RoutingRequestBuilder();

        List<DepotDto> depots = List.of(
            new DepotDto("D1", 40.0, -3.0, 0)
        );

        List<CustomerDto> customers = List.of(
            new CustomerDto("C1", 1, 40.1, -3.1, 1)
        );

        List<VehicleProjection> vehicles = List.of(
            new VehicleProjection("V1", 100, "D1")
        );

        double[][] matrix = {
            {0.0, 10.0},
            {10.0, 0.0}
        };

        context = RoutingContext.builder()
            .depots(depots)
            .customers(customers)
            .vehicles(vehicles)
            .matrix(matrix)
            .solverType(TypeSolver.GREEDY)
            .parameters(Map.of("maxIterations", 100))
            .build();
    }

    // ================= DATA =================

    @Test
    void build_shouldMapContextData() {

        RoutingRequest request = builder.build(context);

        assertThat(request.depots())
            .isSameAs(context.getDepots());

        assertThat(request.customers())
            .isSameAs(context.getCustomers());

        assertThat(request.vehicles())
            .isSameAs(context.getVehicles());
    }

    // ================= MATRIX =================

    @Test
    void build_shouldPreserveMatrix() {

        RoutingRequest request = builder.build(context);

        assertThat(request.distanceMatrix())
            .isSameAs(context.getMatrix());
    }

    // ================= SOLVER =================

    @Test
    void build_shouldPreserveSolverType() {

        RoutingRequest request = builder.build(context);

        assertThat(request.solverType())
            .isEqualTo(TypeSolver.GREEDY);
    }

    // ================= PARAMETERS =================

    @Test
    void build_shouldPreserveParameters() {

        RoutingRequest request = builder.build(context);

        assertThat(request.parameters())
            .isEqualTo(Map.of("maxIterations", 100));
    }

    // ================= PROBLEM ID =================

    @Test
    void build_shouldGenerateValidProblemId() {

        RoutingRequest request = builder.build(context);

        assertThat(request.problemId())
            .isNotBlank();

        UUID parsed = UUID.fromString(request.problemId());

        assertThat(parsed).isNotNull();
    }

    @Test
    void build_shouldGenerateUniqueProblemIds() {

        RoutingRequest first = builder.build(context);
        RoutingRequest second = builder.build(context);

        assertThat(first.problemId())
            .isNotEqualTo(second.problemId());
    }

    // ================= NULL VALUES =================

    @Test
    void build_shouldPreserveNullValues() {

        RoutingContext emptyContext =
            RoutingContext.builder().build();

        RoutingRequest request =
            builder.build(emptyContext);

        assertThat(request.depots()).isNull();
        assertThat(request.customers()).isNull();
        assertThat(request.vehicles()).isNull();
        assertThat(request.distanceMatrix()).isNull();
        assertThat(request.solverType()).isNull();
        assertThat(request.parameters()).isNull();
    }
}