package com.delivera.data.fms.service.solver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.delivera.data.fms.dto.solver.cluster.ClusterConfig;
import com.delivera.data.fms.dto.solver.cluster.DbscanResult;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;
import com.delivera.data.fms.service.FmsOrchestrator;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.service.dataProvider.RoutingContextEnricher;
import com.delivera.data.fms.service.matrix.MatrixContextEnricher;

@ExtendWith(MockitoExtension.class)
class FmsOrchestratorTest {

    @Mock
    private RoutingContextEnricher dataProvider;

    @Mock
    private MatrixContextEnricher matrixBuilder;

    @Mock
    private FmsClusterService cluster;

    @Mock
    private FmsSolverService solver;

    @InjectMocks
    private FmsOrchestrator orchestrator;

    private RoutingContext context;

    @BeforeEach
    void setup() {
        context = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .build();
    }

    // ================= ENRICH CONTEXT =================

    @Test
    void enrichContext_shouldExecuteStepsInOrder() {

        RoutingContext dataContext =
            RoutingContext.builder().build();

        RoutingContext matrixContext =
            RoutingContext.builder().build();

        when(dataProvider.enrich(context))
            .thenReturn(dataContext);

        when(matrixBuilder.enrich(dataContext))
            .thenReturn(matrixContext);

        RoutingContext result =
            orchestrator.enrichContext(context);

        assertThat(result)
            .isSameAs(matrixContext);

        InOrder inOrder = inOrder(
            dataProvider,
            matrixBuilder
        );

        inOrder.verify(dataProvider)
            .enrich(context);

        inOrder.verify(matrixBuilder)
            .enrich(dataContext);
    }

    // ================= FETCH DATA =================

    @Test
    void fetchData_shouldReturnRoutingRequest() {

        RoutingRequest expectedRequest =
            mock(RoutingRequest.class);

        when(dataProvider.enrich(context))
            .thenReturn(context);

        when(matrixBuilder.enrich(context))
            .thenReturn(context);

        when(solver.buildRequest(context))
            .thenReturn(expectedRequest);

        RoutingRequest result =
            orchestrator.fetchData(context);

        assertThat(result)
            .isSameAs(expectedRequest);

        verify(solver).buildRequest(context);
    }

    // ================= SOLVER =================

    @Test
    void executeSolver_shouldCallSolverAfterEnrichment() {

        RoutingResponse expectedResponse =
            mock(RoutingResponse.class);

        when(dataProvider.enrich(context))
            .thenReturn(context);

        when(matrixBuilder.enrich(context))
            .thenReturn(context);

        when(solver.solve(context))
            .thenReturn(expectedResponse);

        RoutingResponse result =
            orchestrator.executeSolver(context);

        assertThat(result)
            .isSameAs(expectedResponse);

        InOrder inOrder = inOrder(
            dataProvider,
            matrixBuilder,
            solver
        );

        inOrder.verify(dataProvider).enrich(context);
        inOrder.verify(matrixBuilder).enrich(context);
        inOrder.verify(solver).solve(context);
    }

    // ================= CLUSTER =================

    @Test
    void executeCluster_shouldCallClusterAfterEnrichment() {

        ClusterConfig config =
            ClusterConfig.builder().build();

        DbscanResult expectedResult =
            mock(DbscanResult.class);

        when(dataProvider.enrich(context))
            .thenReturn(context);

        when(matrixBuilder.enrich(context))
            .thenReturn(context);

        when(cluster.cluster(config, context))
            .thenReturn(expectedResult);

        DbscanResult result =
            orchestrator.executeCluster(config, context);

        assertThat(result)
            .isSameAs(expectedResult);

        InOrder inOrder = inOrder(
            dataProvider,
            matrixBuilder,
            cluster
        );

        inOrder.verify(dataProvider).enrich(context);
        inOrder.verify(matrixBuilder).enrich(context);
        inOrder.verify(cluster).cluster(config, context);
    }

    // ================= ANALYZE =================

    @Test
    void analyze_shouldCallSolverAnalysisAfterEnrichment() {

        Map<String, Object> expectedAnalysis =
            Map.of("is_viable", true);

        when(dataProvider.enrich(context))
            .thenReturn(context);

        when(matrixBuilder.enrich(context))
            .thenReturn(context);

        when(solver.analyze(context))
            .thenReturn(expectedAnalysis);

        Map<String, Object> result =
            orchestrator.analyze(context);

        assertThat(result)
            .isSameAs(expectedAnalysis);

        InOrder inOrder = inOrder(
            dataProvider,
            matrixBuilder,
            solver
        );

        inOrder.verify(dataProvider).enrich(context);
        inOrder.verify(matrixBuilder).enrich(context);
        inOrder.verify(solver).analyze(context);
    }

    @Test
    void validate_shouldAskTheSolverAfterEnrichment() {

        SolverValidationReport expectedReport =
            new SolverValidationReport("GREEDY", true, List.of(), List.of(), null);

        when(dataProvider.enrich(context))
            .thenReturn(context);

        when(matrixBuilder.enrich(context))
            .thenReturn(context);

        when(solver.validate(context))
            .thenReturn(expectedReport);

        assertThat(orchestrator.validate(context))
            .isSameAs(expectedReport);

        InOrder inOrder = inOrder(dataProvider, matrixBuilder, solver);
        inOrder.verify(dataProvider).enrich(context);
        inOrder.verify(matrixBuilder).enrich(context);
        inOrder.verify(solver).validate(context);
    }

    // ================= ERRORS =================

    @Test
    void enrichContext_shouldStopWhenDataProviderFails() {

        RuntimeException expectedException =
            new RuntimeException("Data provider failed");

        when(dataProvider.enrich(context))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> orchestrator.enrichContext(context)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verifyNoInteractions(
            matrixBuilder,
            cluster,
            solver
        );
    }

    @Test
    void executeSolver_shouldNotCallSolverWhenMatrixFails() {

        RuntimeException expectedException =
            new RuntimeException("Matrix generation failed");

        when(dataProvider.enrich(context))
            .thenReturn(context);

        when(matrixBuilder.enrich(context))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> orchestrator.executeSolver(context)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verifyNoInteractions(solver, cluster);
    }

    @Test
    void executeCluster_shouldNotCallClusterWhenEnrichmentFails() {

        ClusterConfig config =
            ClusterConfig.builder().build();

        RuntimeException expectedException =
            new RuntimeException("Data loading failed");

        when(dataProvider.enrich(context))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> orchestrator.executeCluster(config, context)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verifyNoInteractions(
            matrixBuilder,
            cluster,
            solver
        );
    }
}