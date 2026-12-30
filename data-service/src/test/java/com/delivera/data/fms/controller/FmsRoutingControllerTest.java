package com.delivera.data.fms.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import com.delivera.client.config.properties.SecurityUtils;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.Instance.InstanceCatalog;
import com.delivera.data.fms.dto.solver.cluster.ClusterConfig;
import com.delivera.data.fms.dto.solver.cluster.DbscanResult;
import com.delivera.data.fms.dto.solver.cluster.DeliveryWindow;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;
import com.delivera.data.fms.dto.solver.request.SolveClusterRequest;
import com.delivera.data.fms.dto.solver.request.SolveInstanceClusterRequest;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.dto.solver.validation.ValidationIssue;
import com.delivera.data.fms.service.FmsOrchestrator;
import com.delivera.data.fms.service.solver.FmsRoutingService;


@ExtendWith (MockitoExtension.class)
class FmsRoutingControllerTest {

        @Mock 
        private FmsRoutingService fmsRoutingService;

        @Mock
        private FmsOrchestrator orchestrator;   

        @Mock
        private SecurityUtils securityUtils;

        @InjectMocks 
        private FmsRoutingController controller;

        private UUID companyId;

        @BeforeEach 
        void setup() {
        companyId = UUID.randomUUID();
        }
    
        @Test
        void dataGet_shouldReturnRoutingRequest() {

                RoutingRequest request =
                        new RoutingRequest(
                                "test",
                                List.of(),
                                List.of(),
                                List.of(),
                                new double[0][0],
                                null, 
                                Map.of()
                        );

                when(securityUtils.getCurrentCompanyId())
                        .thenReturn(companyId);

                when(orchestrator.fetchData(any()))
                        .thenReturn(request);

                ResponseEntity<RoutingRequest> response =
                        controller.data();

                assertThat(response.getStatusCode().is2xxSuccessful())
                        .isTrue();

                assertThat(response.getBody())
                        .isSameAs(request);
        }
        @Test
        void dataPost_shouldReturnRoutingRequest() {

                DeliveryWindow window = new DeliveryWindow();

                RoutingRequest request =
                        new RoutingRequest(
                                "problem",
                                List.of(),
                                List.of(),
                                List.of(),
                                new double[0][0],
                                null,
                                Map.of()
                        );

                when(securityUtils.getCurrentCompanyId())
                        .thenReturn(companyId);


                when(orchestrator.fetchData(any()))
                        .thenReturn(request);

                ResponseEntity<RoutingRequest> response =
                        controller.data(
                                window
                        );

                assertThat(response.getBody())
                        .isSameAs(request);
        }
        @Test
        void benchmarks_shouldReturnCatalog() {

                InstanceCatalog catalog =
                        mock(InstanceCatalog.class);

                when(fmsRoutingService.getInstanceSummaries())
                        .thenReturn(catalog);

                ResponseEntity<InstanceCatalog> response =
                        controller.benchmarks();

                assertThat(response.getBody())
                        .isSameAs(catalog);
        }
        @Test
        void benchmarkInstance_shouldReturnRequest() {
        
                RoutingRequest request =
                        new RoutingRequest(
                                "A",
                                List.of(),
                                List.of(),
                                List.of(),
                                new double[0][0],
                                null, 
                                Map.of()
                        );
                
                when(orchestrator.fetchData(any()))
                        .thenReturn(request);
                
                ResponseEntity<RoutingRequest> response =
                        controller.benchmarkInstace("A");

                assertThat(response.getBody())
                        .isSameAs(request);
        }
        @Test
        void cluster_shouldUseExistingWindow() {

                DeliveryWindow window = new DeliveryWindow();

                ClusterConfig config =
                        ClusterConfig.builder()
                                .window(window)
                                .build();

                DbscanResult result =
                        DbscanResult.builder()
                                .clusters(List.of())
                                .build();

                when(securityUtils.getCurrentCompanyId())
                        .thenReturn(companyId);

                when(orchestrator.executeCluster(any(), any()))
                        .thenReturn(result);


                ResponseEntity<DbscanResult> response =
                        controller.cluster(
                                TypeSolver.GREEDY,
                                config
                        );

                assertThat(response.getBody())
                        .isSameAs(result);

                assertThat(config.getWindow())
                        .isSameAs(window);
        }
        @Test
        void cluster_shouldCreateDefaultWindowWhenNull() {

                ClusterConfig config =
                        ClusterConfig.builder()
                                .window(null)
                                .build();

                DbscanResult result =
                        DbscanResult.builder()
                                .clusters(List.of())
                                .build();

                when(securityUtils.getCurrentCompanyId())
                        .thenReturn(companyId);

                when(orchestrator.executeCluster(any(), any()))
                        .thenReturn(result);

               

                controller.cluster(
                        TypeSolver.GREEDY,
                        config
                );

                assertThat(config.getWindow())
                        .isNotNull();
        }

        @Test
        void solveCluster_shouldCallService() {

                UUID customer = UUID.randomUUID();
                UUID depot = UUID.randomUUID();

                SolveClusterRequest request =
                        new SolveClusterRequest();

                request.setCustomers(Set.of(customer));
                request.setDepots(Set.of(depot));

                RoutingResponse responseExpected =
                        mock(RoutingResponse.class);

                when(securityUtils.getCurrentCompanyId())
                        .thenReturn(companyId);

                 when(orchestrator.executeSolver(any()))
                        .thenReturn(responseExpected);

                ResponseEntity<RoutingResponse> response =
                        controller.solveCluster(
                                TypeSolver.GREEDY,
                                request
                        );

                assertThat(response.getBody())
                        .isSameAs(responseExpected);
        }
        @Test
        void clusterBenchmarkInstance_shouldReturnDbscanResult() {

                ClusterConfig config =
                        ClusterConfig.builder().build();

                DbscanResult result =
                        DbscanResult.builder()
                                .clusters(List.of())
                                .build();

                when(orchestrator.executeCluster(any(), any()))
                        .thenReturn(result);

                ResponseEntity<DbscanResult> response =
                        controller.clsuterbenchmarkInstace(
                                "A",
                                config
                        );

                assertThat(response.getBody())
                        .isSameAs(result);

        }

        @Test
        void analyzeCluster_shouldAskTheServiceForTheCompanyCluster() {

                SolveClusterRequest request = new SolveClusterRequest();
                request.setCustomers(Set.of(UUID.randomUUID()));
                request.setDepots(Set.of(UUID.randomUUID()));
                Map<String, Object> analysis = Map.of("analysis", Map.of("is_viable", true));

                when(securityUtils.getCurrentCompanyId()).thenReturn(companyId);
                when(orchestrator.analyze(any()))
                        .thenReturn(analysis);
                

                ResponseEntity<Map<String, Object>> response =
                        controller.analyzeCluster(TypeSolver.QISKIT, request);

                assertThat(response.getBody()).isSameAs(analysis);
        }

        @Test
        void analyzeInstanceCluster_shouldAskTheServiceForTheBenchmarkCluster() {

                SolveInstanceClusterRequest request = new SolveInstanceClusterRequest();
                request.setCustomers(Set.of("1", "2"));
                request.setDepots(Set.of("51"));
                Map<String, Object> analysis = Map.of("analysis", Map.of("is_viable", false));

                 when(orchestrator.analyze(any())).thenReturn(analysis);

                ResponseEntity<Map<String, Object>> response =
                        controller.analyzeInstanceCluster(TypeSolver.DWAVE, request, "p01");

                assertThat(response.getBody()).isSameAs(analysis);
        }

        @Test
        void validateCluster_shouldCheckTheCompanyClusterWithItsParameters() {

                SolveClusterRequest request = new SolveClusterRequest();
                request.setCustomers(Set.of(UUID.randomUUID()));
                request.setDepots(Set.of(UUID.randomUUID()));
                request.setParameters(Map.of("populationSize", 5));
                SolverValidationReport report = new SolverValidationReport("GENETIC", false,
                        List.of(new ValidationIssue("PARAMETER_OUT_OF_RANGE", "minimum is 10")), List.of(), null);

                when(securityUtils.getCurrentCompanyId()).thenReturn(companyId);
                ArgumentCaptor<RoutingContext> context = ArgumentCaptor.forClass(RoutingContext.class);
                when(orchestrator.validate(context.capture())).thenReturn(report);

                ResponseEntity<SolverValidationReport> response =
                        controller.validateCluster(TypeSolver.GENETIC, request);

                assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
                assertThat(response.getBody()).isSameAs(report);
                assertThat(context.getValue().getSolverType()).isEqualTo(TypeSolver.GENETIC);
                assertThat(context.getValue().getParameters()).containsEntry("populationSize", 5);
        }

        @Test
        void validateInstanceCluster_shouldCheckTheBenchmarkCluster() {

                SolveInstanceClusterRequest request = new SolveInstanceClusterRequest();
                request.setCustomers(Set.of("1", "2"));
                request.setDepots(Set.of("51"));
                SolverValidationReport report = new SolverValidationReport("QISKIT", true, List.of(), List.of(), null);

                ArgumentCaptor<RoutingContext> context = ArgumentCaptor.forClass(RoutingContext.class);
                when(orchestrator.validate(context.capture())).thenReturn(report);

                ResponseEntity<SolverValidationReport> response =
                        controller.validateInstanceCluster(TypeSolver.QISKIT, request, "p01");

                assertThat(response.getBody()).isSameAs(report);
                assertThat(context.getValue().getInstanceId()).isEqualTo("p01");
        }
}
