package com.delivera.data.fms.service;

import com.delivera.client.config.properties.SecurityUtils;
import com.delivera.data.depot.dto.RoutableUnit;
import com.delivera.data.depot.repository.OperationalUnitRepository;

import com.delivera.data.fms.dto.solver.cluster.ClusterConfig;
import com.delivera.data.fms.dto.solver.cluster.DbscanResult;
import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.data.VehicleDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.service.solver.FmsAvailableSolvers;
import com.delivera.data.fms.service.solver.FmsClusterService;
import com.delivera.data.fms.service.solver.FmsRoutingServiceImpl;
import com.delivera.data.order.dto.RoutableOrder;
import com.delivera.data.order.repository.OrderRepository;
import com.delivera.data.vehicle.repository.VehicleRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.delivera.data.fms.dto.solver.Instance.InstanceCatalog;
import com.delivera.data.fms.dto.solver.Instance.InstanceDetail;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.service.solver.SolverClient;

import static org.mockito.Mockito.*;

import com.delivera.data.fms.dto.solver.Instance.InstanceDetail;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;

import org.mockito.ArgumentCaptor;

@ExtendWith(MockitoExtension.class)
class FmsRoutingServiceImplTest {

    @Mock
    private RestClient fmsRoutingClient;

    @Mock
    private OperationalUnitRepository unitRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private SolverClient solverClient;

    @Mock
    private FmsAvailableSolvers fmsAvailableSolvers;

    @Mock
    private SecurityUtils securityUtils;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private FmsClusterService clusterService;

    @InjectMocks
    private FmsRoutingServiceImpl service;

    private UUID companyId;
    private UUID depot1Id;
    private UUID depot2Id;
    private UUID customer1Id;
    private UUID customer2Id;

    @BeforeEach
    void setUp() {
        companyId = UUID.randomUUID();
        depot1Id = UUID.randomUUID();
        depot2Id = UUID.randomUUID();
        customer1Id = UUID.randomUUID();
        customer2Id = UUID.randomUUID();
    }

    private void prepareScenario() {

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
                anySet()))
                .thenReturn(List.of(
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

    @Test
    void coreCreateRequest_shouldBuildRoutingRequest() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        false,
                        false
                );

        assertThat(request).isNotNull();

        assertThat(request.solverType())
                .isEqualTo(TypeSolver.GREEDY);

        assertThat(request.problemId())
                .isNotBlank();

        assertThat(request.depots())
                .hasSize(1);

        assertThat(request.customers())
                .hasSize(2);

        assertThat(request.vehicles())
                .hasSize(1);
    }

    // Los dos backends cuanticos viajan al gateway con el mismo nombre que alli.
    @ParameterizedTest
    @EnumSource(value = TypeSolver.class, names = {"QISKIT", "DWAVE"})
    void coreCreateRequest_shouldKeepQuantumSolverType(TypeSolver solverType) {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        solverType,
                        new DeliveryWindow(),
                        false,
                        false
                );

        assertThat(request.solverType())
                .isEqualTo(solverType);
    }

    @Test
    void coreCreateRequest_shouldOnlyIncludeDepotsWithVehicles() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        false,
                        false
                );

        assertThat(request.depots()).hasSize(1);

        assertThat(request.depots().get(0).id())
                .isEqualTo(depot1Id.toString());
    }

    @Test
    void coreCreateRequest_shouldIncludeAllDepots() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        true,
                        false
                );

        assertThat(request.depots()).hasSize(2);
    }

    @Test
    void coreCreateRequest_shouldGenerateSequentialIndexes() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        true,
                        false
                );

        assertThat(request.depots().get(0).matrixIndex())
                .isEqualTo(0);

        assertThat(request.depots().get(1).matrixIndex())
                .isEqualTo(1);

        assertThat(request.customers().get(0).matrixIndex())
                .isEqualTo(2);

        assertThat(request.customers().get(1).matrixIndex())
                .isEqualTo(3);
    }

    @Test
    void coreCreateRequest_shouldGenerateCorrectMatrixSize() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        true,
                        true
                );

        int totalNodes =
                request.depots().size()
                + request.customers().size();

        assertThat(request.distanceMatrix().length).isEqualTo(totalNodes);

        for (double[] row : request.distanceMatrix()) {
            assertThat(row).hasSize(totalNodes);
        }
    }

    @Test
    void coreCreateRequest_shouldGenerateZeroDistanceOnDiagonal() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        true,
                        true
                );

        double[][] matrix = request.distanceMatrix();

        for (int i = 0; i < matrix.length; i++) {
            assertThat(matrix[i][i]).isZero();
        }
    }

    @Test
    void coreCreateRequest_shouldGenerateSymmetricDistanceMatrix() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        true,
                        true
                );

        double[][] matrix = request.distanceMatrix();

        for (int i = 0; i < matrix.length; i++) {
            for (int j = 0; j < matrix.length; j++) {

                assertThat(matrix[i][j])
                        .isEqualTo(matrix[j][i]);
            }
        }
    }

    @Test
    void coreCreateRequest_shouldMapVehicleCorrectly() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        false,
                        true
                );

        VehicleProjection vehicle =
                request.vehicles().get(0);

        assertThat(vehicle.getCapacity())
                .isEqualTo(100);

        assertThat(vehicle.getStartDepotId())
                .isEqualTo(depot1Id.toString());
    }

    @Test
    void coreCreateRequest_shouldMapCustomerDemandToOne() {

        prepareScenario();

        RoutingRequest request =
                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        new DeliveryWindow(),
                        false,
                        true
                );

        assertThat(request.customers())
                .allMatch(customer -> customer.demand().equals(1));
    }

    @Test
    void getRoutingRequestForCompany_shouldBuildRequest() {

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
                )
        ));

        RoutingRequest request =
                service.getRoutingRequestForCompany(
                        companyId,
                        TypeSolver.GREEDY,
                        false,
                        false
                );

        assertThat(request.depots()).hasSize(1);
        assertThat(request.customers()).hasSize(1);
        assertThat(request.vehicles()).hasSize(1);
    }


        @Test
        void coreCreateRequest_shouldUseDefaultDateRangeWhenDatesAreNull() {

                DeliveryWindow window = new DeliveryWindow();
                window.setIncludeNullsFromDate(true);
                window.setIncludeNullsToDate(true);

                when(vehicleRepository.findDTOsByCompanyId(companyId))
                        .thenReturn(List.of());

                when(unitRepository.findRotubleUnitsByCompanyId(companyId))
                        .thenReturn(List.of());

                when(orderRepository.searchRoutableOrders(
                        any(),
                        anyBoolean(),
                        anyBoolean(),
                        any(),
                        any(),
                        anySet()
                )).thenReturn(List.of());

                service.coreCreateRequest(
                        companyId,
                        TypeSolver.GREEDY,
                        window,
                        false,
                        false
                );

                verify(orderRepository)
                .searchRoutableOrders(
                        eq(companyId),
                        eq(true),
                        eq(true),
                        eq(Instant.parse("1900-01-01T00:00:00Z")),
                        eq(Instant.parse("9999-12-31T23:59:59Z")),
                        anySet()
                );
        }

        @Test
        void clusters_shouldDelegateToClusterService() {
        
            ClusterConfig config = mock(ClusterConfig.class);
        
            RoutingRequest request =
                    new RoutingRequest(
                            "test",
                            List.of(),
                            List.of(),
                            List.of(),
                            new double[0][0],
                            TypeSolver.GREEDY,
                            Map.of()
                    );
        
            DbscanResult expected =
                    DbscanResult.builder()
                            .clusters(List.of())
                            .build();
        
            when(clusterService.clusterClients(
                    config,
                    request.customers(),
                    request.depots(),
                    request.distanceMatrix()
            )).thenReturn(expected);
        
            DbscanResult result =
                    service.clusters(
                            config,
                            request
                    );
        
            assertThat(result)
                    .isSameAs(expected);
        
            verify(clusterService)
                    .clusterClients(
                            config,
                            request.customers(),
                            request.depots(),
                            request.distanceMatrix()
                    );
        }
        @Test
        void clustersForCompany_shouldBuildRequestAndCluster() {

                UUID companyId = UUID.randomUUID();

                ClusterConfig config =
                        ClusterConfig.builder()
                                .build();

                RoutingRequest request =
                        new RoutingRequest(
                                "test",
                                List.of(),
                                List.of(),
                                List.of(),
                                new double[0][0],
                                TypeSolver.GREEDY, 
                                Map.of()
                        );

                DbscanResult expected =
                        DbscanResult.builder()
                                .clusters(List.of())
                                .build();

                FmsRoutingServiceImpl spy =
                        Mockito.spy(service);

                doReturn(request)
                        .when(spy)
                        .coreCreateRequest(
                                eq(companyId),
                                eq(TypeSolver.GREEDY),
                                eq(config.getWindow()),
                                eq(false),
                                eq(true)
                        );

                doReturn(expected)
                        .when(spy)
                        .clusters(
                                config,
                                request
                        );

                DbscanResult result =
                        spy.clustersForCompany(
                                companyId,
                                config,
                                TypeSolver.GREEDY,
                                true
                        );

                assertThat(result)
                        .isSameAs(expected);
        }
        @Test
        void getRoutingRequestForCompany_custom_shouldBuildRequest() {
        
            UUID depotId = UUID.randomUUID();
            UUID customerId = UUID.randomUUID();
        
            Set<UUID> depots = Set.of(depotId);
            Set<UUID> customers = Set.of(customerId);
        
            when(vehicleRepository.retrieveDTOsByCompanyIdInSelectedDepots(
                    companyId,
                    depots
            )).thenReturn(List.of(
                    new VehicleDto(
                            UUID.randomUUID(),
                            100,
                            depotId
                    )
            ));
        
            when(unitRepository.retrieveDepotsByCompanyId(
                    companyId,
                    depots
            )).thenReturn(List.of(
                    new RoutableUnit(
                            depotId,
                            BigDecimal.valueOf(40),
                            BigDecimal.valueOf(-3)
                    )
            ));
        
            when(orderRepository.retrieveSelectedClientsByCompanyIdAndStatus(
                    eq(companyId),
                    anySet(),
                    eq(customers)
            )).thenReturn(List.of(
                    new RoutableOrder(
                            customerId,
                            BigDecimal.valueOf(41),
                            BigDecimal.valueOf(-4)
                    )
            ));
        
            RoutingRequest result =
                    service.getRoutingRequestForCompany(
                            companyId,
                            customers,
                            depots,
                            TypeSolver.GREEDY
                    );
        
            assertThat(result.depots())
                    .hasSize(1);
        
            assertThat(result.customers())
                    .hasSize(1);
        
            assertThat(result.vehicles())
                    .hasSize(1);
        
            assertThat(result.distanceMatrix().length)
                    .isEqualTo(2);
        }
        @Test
        void getInstanceSummaries_shouldReturnCatalog() {

                // ARRANGE
                InstanceCatalog expected =
                        mock(InstanceCatalog.class);

                mockGetRequest(
                        "/api/v1/fms/instances",
                        InstanceCatalog.class,
                        expected
                );

                // ACT
                InstanceCatalog result =
                        service.getInstanceSummaries();

                // ASSERT
                assertThat(result)
                        .isSameAs(expected);
        }

       @Test
        void getInstance_shouldBuildRoutingRequest() {

                // ARRANGE
                DepotDto depot =
                        new DepotDto("D1", 40.0, -3.0, 0);

                CustomerDto customer =
                        new CustomerDto("C1", 1, 40.1, -3.1, 1);

                VehicleProjection vehicle =
                        new VehicleProjection("V1", 100, "D1");

                InstanceDetail detail =
                        new InstanceDetail(
                        null,
                        List.of(depot),
                        List.of(customer),
                        List.of(vehicle)
                        );

                mockGetRequest(
                        "/api/v1/fms/instances/P01",
                        InstanceDetail.class,
                        detail
                );

                // ACT
                RoutingRequest result =
                        service.getInstance(
                        "P01",
                        TypeSolver.GREEDY,
                        false
                        );

                // ASSERT
                assertThat(result.depots())
                        .containsExactly(depot);

                assertThat(result.customers())
                        .containsExactly(customer);

                assertThat(result.vehicles())
                        .containsExactly(vehicle);

                assertThat(result.solverType())
                        .isEqualTo(TypeSolver.GREEDY);

                assertThat(result.distanceMatrix().length)
                        .isZero();
        }

        @Test
        void getInstance_shouldBuildDistanceMatrixWhenEnabled() {

                // ARRANGE
                DepotDto depot =
                        new DepotDto("D1", 40.0, -3.0, 0);

                CustomerDto customer =
                        new CustomerDto("C1", 1, 41.0, -4.0, 1);

                InstanceDetail detail =
                        new InstanceDetail(
                        null,
                        List.of(depot),
                        List.of(customer),
                        List.of()
                        );

                mockGetRequest(
                        "/api/v1/fms/instances/P01",
                        InstanceDetail.class,
                        detail
                );

                // ACT
                RoutingRequest result =
                        service.getInstance(
                        "P01",
                        TypeSolver.GREEDY,
                        true
                        );

                // ASSERT
                double[][] matrix = result.distanceMatrix();

                assertThat(matrix.length)
                        .isEqualTo(2);

                assertThat(matrix[0][0])
                        .isZero();

                assertThat(matrix[1][1])
                        .isZero();

                assertThat(matrix[0][1])
                        .isGreaterThan(0);

                assertThat(matrix[0][1])
                        .isEqualTo(matrix[1][0]);
        }

        @Test
        void solverForInstance_shouldFilterAndSolve() {

                // ARRANGE

                List<DepotDto> depots = List.of(
                        new DepotDto("D1", 40.0, -3.0, 0),
                        new DepotDto("D2", 41.0, -4.0, 1),
                        new DepotDto("D3", 42.0, -5.0, 2)
                );

                List<CustomerDto> customers = List.of(
                        new CustomerDto("C1", 1, 40.1, -3.1, 3),
                        new CustomerDto("C2", 1, 41.1, -4.1, 4),
                        new CustomerDto("C3", 1, 42.1, -5.1, 5),
                        new CustomerDto("C4", 1, 43.1, -6.1, 6)
                );

                List<VehicleProjection> vehicles = List.of(
                        new VehicleProjection("V1", 100, "D1"),
                        new VehicleProjection("V2", 100, "D2"),
                        new VehicleProjection("V3", 100, "D3")
                );

                InstanceDetail detail = new InstanceDetail(
                        null,
                        depots,
                        customers,
                        vehicles
                );

                mockGetRequest(
                        "/api/v1/fms/instances/P01",
                        InstanceDetail.class,
                        detail
                );

                RoutingResponse expectedResponse =
                        mock(RoutingResponse.class);

                when(solverClient.solve(any(RoutingRequest.class)))
                        .thenReturn(expectedResponse);

                // ACT

                RoutingResponse result =
                        service.solverForInstance(
                        "P01",
                        Set.of("C1", "C3"),
                        Set.of("D2"),
                        TypeSolver.GREEDY
                        );

                // ASSERT

                assertThat(result)
                        .isSameAs(expectedResponse);

                ArgumentCaptor<RoutingRequest> captor =
                        ArgumentCaptor.forClass(RoutingRequest.class);

                verify(solverClient).solve(captor.capture());

                RoutingRequest request = captor.getValue();

                // DEPOTS

                assertThat(request.depots())
                        .extracting(DepotDto::id)
                        .containsExactly("D2");

                // CUSTOMERS

                assertThat(request.customers())
                        .extracting(CustomerDto::id)
                        .containsExactly("C1", "C3");

                // VEHICLES

                assertThat(request.vehicles())
                        .extracting(VehicleProjection::getId)
                        .containsExactly("V2");

                // INDEXES

                assertThat(request.depots())
                        .extracting(DepotDto::matrixIndex)
                        .containsExactly(0);

                assertThat(request.customers())
                        .extracting(CustomerDto::matrixIndex)
                        .containsExactly(1, 2);

                // MATRIX

                assertThat(request.distanceMatrix().length)
                        .isEqualTo(3);

                for (double[] row : request.distanceMatrix()) {
                        assertThat(row.length).isEqualTo(3);
                }

                // SOLVER

                assertThat(request.solverType())
                        .isEqualTo(TypeSolver.GREEDY);
        }

        @Test
        void clustersForInstance_shouldBuildAndCluster() {

                DepotDto depot = new DepotDto(
                        "D1", 40.0, -3.0, 0
                );

                CustomerDto customer = new CustomerDto(
                        "C1", 1, 41.0, -4.0, 1
                );

                InstanceDetail detail = new InstanceDetail(
                        null,
                        List.of(depot),
                        List.of(customer),
                        List.of()
                );

                mockGetRequest(
                        "/api/v1/fms/instances/P01",
                        InstanceDetail.class,
                        detail
                );

                ClusterConfig config = ClusterConfig.builder().build();

                DbscanResult expected = DbscanResult.builder()
                        .clusters(List.of())
                        .build();

                when(clusterService.clusterClients(
                        eq(config),
                        anyList(),
                        anyList(),
                        any(double[][].class)
                )).thenReturn(expected);

                DbscanResult result = service.clustersForInstance(
                        "P01",
                        config,
                        TypeSolver.GREEDY
                );

                assertThat(result).isSameAs(expected);

                ArgumentCaptor<double[][]> matrixCaptor =
                        ArgumentCaptor.forClass(double[][].class);

                verify(clusterService).clusterClients(
                        eq(config),
                        eq(List.of(customer)),
                        eq(List.of(depot)),
                        matrixCaptor.capture()
                );

                double[][] matrix = matrixCaptor.getValue();

                assertThat(matrix.length).isEqualTo(2);
                assertThat(matrix[0][1]).isGreaterThan(0);
                assertThat(matrix[0][1]).isEqualTo(matrix[1][0]);
        }

        @Test
        void solverForCompany_shouldBuildAndSolve() {

                Set<UUID> customers = Set.of(customer1Id);
                Set<UUID> depots = Set.of(depot1Id);

                RoutingRequest request = new RoutingRequest(
                        "test",
                        List.of(),
                        List.of(),
                        List.of(),
                        new double[0][0],
                        TypeSolver.GREEDY,
                        Map.of()
                );

                RoutingResponse expected =
                        mock(RoutingResponse.class);

                FmsRoutingServiceImpl spy = Mockito.spy(service);

                doReturn(request).when(spy)
                        .getRoutingRequestForCompany(
                        companyId,
                        customers,
                        depots,
                        TypeSolver.GREEDY
                        );

                when(solverClient.solve(request))
                        .thenReturn(expected);

                RoutingResponse result = spy.solverForCompany(
                        companyId,
                        customers,
                        depots,
                        TypeSolver.GREEDY
                );

                assertThat(result).isSameAs(expected);

                verify(spy).getRoutingRequestForCompany(
                        companyId,
                        customers,
                        depots,
                        TypeSolver.GREEDY
                );

                verify(solverClient).solve(request);
        }

        @SuppressWarnings("unchecked")
        @Test
        void analyzeForCompany_shouldBuildAndAnalyze() {

                Set<UUID> customers = Set.of(customer1Id);
                Set<UUID> depots = Set.of(depot1Id);

                RoutingRequest request = new RoutingRequest(
                        "test",
                        List.of(),
                        List.of(),
                        List.of(),
                        new double[0][0],
                        TypeSolver.QISKIT,
                        Map.of()
                );

                Map<String, Object> expected =
                        Map.of("is_viable", true);

                FmsRoutingServiceImpl spy = Mockito.spy(service);

                doReturn(request).when(spy)
                        .getRoutingRequestForCompany(
                        companyId,
                        customers,
                        depots,
                        TypeSolver.QISKIT
                        );

                RestClient.ResponseSpec responseSpec =
                        mockPostAnalyze();

                when(responseSpec.body(
                        any(ParameterizedTypeReference.class)
                )).thenReturn(expected);

                Map<String, Object> result = spy.analyzeForCompany(
                        companyId,
                        customers,
                        depots,
                        TypeSolver.QISKIT
                );

                assertThat(result).isEqualTo(expected);

                verify(spy).getRoutingRequestForCompany(
                        companyId,
                        customers,
                        depots,
                        TypeSolver.QISKIT
                );
        }

        @SuppressWarnings("unchecked")
        @Test
        void analyzeForInstance_shouldFilterAndAnalyze() {

                InstanceDetail detail = new InstanceDetail(
                        null,
                        List.of(
                        new DepotDto("D1", 40.0, -3.0, 0),
                        new DepotDto("D2", 41.0, -4.0, 1)
                        ),
                        List.of(
                        new CustomerDto("C1", 1, 40.1, -3.1, 2),
                        new CustomerDto("C2", 1, 41.1, -4.1, 3)
                        ),
                        List.of(
                        new VehicleProjection("V1", 100, "D1"),
                        new VehicleProjection("V2", 100, "D2")
                        )
                );

                mockGetRequest(
                        "/api/v1/fms/instances/P01",
                        InstanceDetail.class,
                        detail
                );

                RestClient.ResponseSpec responseSpec =
                        mockPostAnalyze();

                Map<String, Object> expected =
                        Map.of("is_viable", true);

                when(responseSpec.body(
                        any(ParameterizedTypeReference.class)
                )).thenReturn(expected);

                Map<String, Object> result = service.analyzeForInstance(
                        "P01",
                        Set.of("C2"),
                        Set.of("D2"),
                        TypeSolver.QISKIT
                );

                assertThat(result).isEqualTo(expected);
        }

        // ========================= HELPER =================================

        private <T> void mockGetRequest(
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

        private RestClient.ResponseSpec mockPostAnalyze() {

                RestClient.RequestBodyUriSpec bodySpec =
                        mock(RestClient.RequestBodyUriSpec.class);

                RestClient.ResponseSpec responseSpec =
                        mock(RestClient.ResponseSpec.class);

                doReturn(bodySpec)
                        .when(fmsRoutingClient)
                        .post();

                doReturn(bodySpec)
                        .when(bodySpec)
                        .uri("/api/v1/fms/routing/analyze");

                doReturn(bodySpec)
                        .when(bodySpec)
                        .contentType(MediaType.APPLICATION_JSON);

                doReturn(bodySpec)
                        .when(bodySpec)
                        .body(any(RoutingRequest.class));

                when(bodySpec.retrieve())
                        .thenReturn(responseSpec);

                return responseSpec;
        }

}