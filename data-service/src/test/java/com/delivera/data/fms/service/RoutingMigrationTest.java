package com.delivera.data.fms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestClient;

import com.delivera.data.depot.dto.RoutableUnit;
import com.delivera.data.depot.repository.OperationalUnitRepository;
import com.delivera.data.fms.dto.solver.Instance.InstanceDetail;
import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.dto.solver.info.MatrixType;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;

import com.delivera.data.fms.service.dataProvider.*;
import com.delivera.data.fms.service.mapper.*;
import com.delivera.data.fms.service.matrix.*;
import com.delivera.data.fms.service.solver.*;

import com.delivera.data.order.dto.RoutableOrder;
import com.delivera.data.order.repository.OrderRepository;
import com.delivera.data.vehicle.repository.VehicleRepository;

class RoutingMigrationTest {

    private VehicleRepository vehicleRepository;
    private OperationalUnitRepository unitRepository;
    private OrderRepository orderRepository;
    private RestClient fmsRoutingClient;
    private FmsClusterService clusterService;
    private SolverClient solverClient;

    private FmsRoutingServiceImpl legacy;
    private FmsOrchestrator modern;

    private UUID companyId;
    private UUID depot1Id;
    private UUID depot2Id;
    private UUID customer1Id;
    private UUID customer2Id;

    @BeforeEach
    void setup() {

        vehicleRepository = mock(VehicleRepository.class);
        unitRepository = mock(OperationalUnitRepository.class);
        orderRepository = mock(OrderRepository.class);
        fmsRoutingClient = mock(RestClient.class);
        clusterService = mock(FmsClusterService.class);
        solverClient = mock(SolverClient.class);

        companyId = UUID.randomUUID();
        depot1Id = UUID.randomUUID();
        depot2Id = UUID.randomUUID();
        customer1Id = UUID.randomUUID();
        customer2Id = UUID.randomUUID();

        legacy = new FmsRoutingServiceImpl(
            fmsRoutingClient,
            unitRepository,
            orderRepository,
            vehicleRepository,
            clusterService,
            solverClient
        );

        VehicleMapper vehicleMapper = new VehicleMapper();
        DepotMapper depotMapper = new DepotMapper();
        CustomerMapper customerMapper = new CustomerMapper();

        CompanyRoutingContextProvider companyProvider =
            new CompanyRoutingContextProvider(
                unitRepository,
                orderRepository,
                vehicleRepository,
                vehicleMapper,
                depotMapper,
                customerMapper
            );

        BenchmarkRoutingContextProvider benchmarkProvider =
            new BenchmarkRoutingContextProvider(solverClient);

        RoutingContextProviderFactory providerFactory =
            new RoutingContextProviderFactory(
                List.of(companyProvider, benchmarkProvider)
            );

        RoutingContextEnricher dataEnricher =
            new RoutingContextEnricher(providerFactory);

        MatrixFactory matrixFactory = new MatrixFactory(
            List.of(
                new HaversineDistanceMatrixStrategy(),
                new EuclideanDistanceMatrixStrategy()
            )
        );

        MatrixContextEnricher matrixEnricher =
            new MatrixContextEnricher(matrixFactory);

        RoutingRequestBuilder requestBuilder =
            new RoutingRequestBuilder();

        FmsSolverService solverService =
            new FmsSolverService(
                requestBuilder,
                solverClient
            );

        modern = new FmsOrchestrator(
            dataEnricher,
            matrixEnricher,
            clusterService,
            solverService
        );
    }

    // ================= HELPERS =================

    private void mockCompanyData() {

        when(vehicleRepository.findDTOsByCompanyId(companyId))
            .thenReturn(List.of(
                new VehicleDto(
                    UUID.randomUUID(),
                    100,
                    depot1Id
                )
            ));

        when(unitRepository.findRotubleUnitsByCompanyId(companyId))
            .thenReturn(List.of(
                new RoutableUnit(
                    depot1Id,
                    BigDecimal.valueOf(40.0),
                    BigDecimal.valueOf(-3.0)
                ),
                new RoutableUnit(
                    depot2Id,
                    BigDecimal.valueOf(41.0),
                    BigDecimal.valueOf(-4.0)
                )
            ));

        when(orderRepository.searchRoutableOrders(
            eq(companyId),
            anyBoolean(),
            anyBoolean(),
            any(),
            any(),
            anySet()
        )).thenReturn(List.of(
            new RoutableOrder(
                customer1Id,
                BigDecimal.valueOf(39.0),
                BigDecimal.valueOf(-2.0)
            ),
            new RoutableOrder(
                customer2Id,
                BigDecimal.valueOf(38.0),
                BigDecimal.valueOf(-1.0)
            )
        ));
    }

    private void mockCompanySubsetData() {

        Set<UUID> depots = Set.of(depot1Id);
        Set<UUID> customers = Set.of(customer1Id);

        when(vehicleRepository.retrieveDTOsByCompanyIdInSelectedDepots(
            companyId,
            depots
        )).thenReturn(List.of(
            new VehicleDto(
                UUID.randomUUID(),
                100,
                depot1Id
            )
        ));

        when(unitRepository.retrieveDepotsByCompanyId(
            companyId,
            depots
        )).thenReturn(List.of(
            new RoutableUnit(
                depot1Id,
                BigDecimal.valueOf(40.0),
                BigDecimal.valueOf(-3.0)
            )
        ));

        when(orderRepository.retrieveSelectedClientsByCompanyIdAndStatus(
            eq(companyId),
            anySet(),
            eq(customers)
        )).thenReturn(List.of(
            new RoutableOrder(
                customer1Id,
                BigDecimal.valueOf(39.0),
                BigDecimal.valueOf(-2.0)
            )
        ));
    }

    private InstanceDetail benchmarkDetail() {

        return new InstanceDetail(
            null,
            List.of(
                new DepotDto("D1", 40.0, -3.0, 0),
                new DepotDto("D2", 41.0, -4.0, 1)
            ),
            List.of(
                new CustomerDto("C1", 1, 39.0, -2.0, 2),
                new CustomerDto("C2", 1, 38.0, -1.0, 3)
            ),
            List.of(
                new VehicleProjection("V1", 100, "D1"),
                new VehicleProjection("V2", 100, "D2")
            )
        );
    }

    private void mockBenchmarkData() {

        InstanceDetail detail = benchmarkDetail();

        // Pipeline nuevo
        when(solverClient.getInstanceById("P01"))
            .thenReturn(detail);

        // Pipeline legacy
        mockLegacyGetRequest(
            "/api/v1/fms/instances/P01",
            InstanceDetail.class,
            detail
        );
    }

    // ================= COMPANY ALL =================

    @Test
    void companyAll_shouldGenerateEquivalentRequest() {

        mockCompanyData();

        RoutingRequest oldRequest =
            legacy.coreCreateRequest(
                companyId,
                TypeSolver.GREEDY,
                DeliveryWindow.allOrders(),
                true,
                false
            );

        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .showAllDepots(true)
            .buildMatrix(false)
            .solverType(TypeSolver.GREEDY)
            .parameters(Map.of())
            .build();

        RoutingRequest newRequest =
            modern.fetchData(context);

        assertEquivalent(oldRequest, newRequest);
    }

    // ================= COMPANY SUBSET =================

    @Test
    void companySubset_shouldGenerateEquivalentRequest() {

        mockCompanySubsetData();

        Set<UUID> depots = Set.of(depot1Id);
        Set<UUID> customers = Set.of(customer1Id);

        RoutingRequest oldRequest =
            legacy.getRoutingRequestForCompany(
                companyId,
                customers,
                depots,
                TypeSolver.GREEDY
            );

        RoutingContext context = RoutingContext.builder()
            .companyId(companyId)
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.SUBSET)
            .depotIds(depots)
            .customerIds(customers)
            .solverType(TypeSolver.GREEDY)
            .buildMatrix(true)
            .matrixType(MatrixType.HAVERSINE)
            .parameters(Map.of())
            .build();

        RoutingRequest newRequest =
            modern.fetchData(context);

        assertEquivalent(oldRequest, newRequest);
    }

    // ================= BENCHMARK ALL =================

    @Test
    void benchmarkAll_shouldGenerateEquivalentRequest() {

        mockBenchmarkData();

        RoutingRequest oldRequest =
            legacy.getInstance(
                "P01",
                TypeSolver.GREEDY,
                false
            );

        RoutingContext context = RoutingContext.builder()
            .instanceId("P01")
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.ALL)
            .solverType(TypeSolver.GREEDY)
            .buildMatrix(false)
            .parameters(Map.of())
            .build();

        RoutingRequest newRequest =
            modern.fetchData(context);

        assertEquivalent(oldRequest, newRequest);
    }

    // ================= BENCHMARK SUBSET =================

   @Test
    void benchmarkSubset_shouldGenerateEquivalentRequest() {

        // ARRANGE
        mockBenchmarkData();

        Set<String> depots = Set.of("D1");
        Set<String> customers = Set.of("C2");

        // LEGACY
        legacy.solverForInstance(
            "P01",
            customers,
            depots,
            TypeSolver.GREEDY
        );

        ArgumentCaptor<RoutingRequest> captor =
            ArgumentCaptor.forClass(RoutingRequest.class);

        verify(solverClient)
            .solve(captor.capture());

        RoutingRequest oldRequest =
            captor.getValue();

        // MODERN
        RoutingContext context = RoutingContext.builder()
            .instanceId("P01")
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.SUBSET)
            .benchmarkDepotIds(depots)
            .benchmarkCustomerIds(customers)
            .solverType(TypeSolver.GREEDY)
            .buildMatrix(true)
            .matrixType(MatrixType.HAVERSINE)
            .parameters(Map.of())
            .build();

        RoutingRequest newRequest =
            modern.fetchData(context);

        // ASSERT
        assertEquivalent(oldRequest, newRequest);
    }

    // HELPER

    private <T> void mockLegacyGetRequest(
        String uri,
        Class<T> responseType,
        T response
    ) {
        @SuppressWarnings("unchecked")
        RestClient.RequestHeadersUriSpec<?> uriSpec =
            mock(RestClient.RequestHeadersUriSpec.class);

        RestClient.ResponseSpec responseSpec =
            mock(RestClient.ResponseSpec.class);

        doReturn(uriSpec)
            .when(fmsRoutingClient)
            .get();

        doReturn(uriSpec)
            .when(uriSpec)
            .uri(uri);

        when(uriSpec.retrieve())
            .thenReturn(responseSpec);

        when(responseSpec.body(responseType))
            .thenReturn(response);
    }

    private void assertEquivalent(
        RoutingRequest expected,
        RoutingRequest actual
    ) {

        assertThat(actual.depots())
            .isEqualTo(expected.depots());

        assertThat(actual.customers())
            .isEqualTo(expected.customers());

        assertThat(actual.vehicles())
            .usingRecursiveFieldByFieldElementComparator()
            .containsExactlyElementsOf(expected.vehicles());

        assertThat(actual.solverType())
            .isEqualTo(expected.solverType());

        assertThat(actual.parameters())
            .isEqualTo(expected.parameters());

        assertThat(actual.problemId())
            .isNotBlank();

        assertThat(expected.problemId())
            .isNotBlank();

       double[][] expectedMatrix = expected.distanceMatrix();
        double[][] actualMatrix = actual.distanceMatrix();

        boolean expectedEmpty =
            expectedMatrix == null || expectedMatrix.length == 0;

        boolean actualEmpty =
            actualMatrix == null || actualMatrix.length == 0;

        if (expectedEmpty || actualEmpty) {
            assertThat(actualEmpty)
                .isEqualTo(expectedEmpty);
        } else {
            MatrixTestHelper.assertMatrixEquals(
                actualMatrix,
                expectedMatrix
            );
        }
    }
}