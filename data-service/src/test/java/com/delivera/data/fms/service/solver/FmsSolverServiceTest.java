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
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;

@ExtendWith(MockitoExtension.class)
class FmsSolverServiceTest {

    @Mock
    private RoutingRequestBuilder requestBuilder;

    @Mock
    private SolverClient solverClient;

    @InjectMocks
    private FmsSolverService service;

    private RoutingContext context;
    private RoutingRequest request;

    @BeforeEach
    void setup() {

        context = RoutingContext.builder()
            .solverType(TypeSolver.GREEDY)
            .build();

        request = mock(RoutingRequest.class);
    }

    // ================= SOLVE =================

    @Test
    void solve_shouldBuildRequestAndCallSolverClient() {

        RoutingResponse expectedResponse =
            mock(RoutingResponse.class);

        when(requestBuilder.build(context))
            .thenReturn(request);

        when(solverClient.solve(request))
            .thenReturn(expectedResponse);

        RoutingResponse result =
            service.solve(context);

        assertThat(result)
            .isSameAs(expectedResponse);

        InOrder inOrder = inOrder(
            requestBuilder,
            solverClient
        );

        inOrder.verify(requestBuilder)
            .build(context);

        inOrder.verify(solverClient)
            .solve(request);
    }

    // ================= ANALYZE =================

    @Test
    void analyze_shouldBuildRequestAndCallAnalyze() {

        Map<String, Object> expectedAnalysis =
            Map.of("is_viable", true);

        when(requestBuilder.build(context))
            .thenReturn(request);

        when(solverClient.analyze(request))
            .thenReturn(expectedAnalysis);

        Map<String, Object> result =
            service.analyze(context);

        assertThat(result)
            .isSameAs(expectedAnalysis);

        InOrder inOrder = inOrder(
            requestBuilder,
            solverClient
        );

        inOrder.verify(requestBuilder)
            .build(context);

        inOrder.verify(solverClient)
            .analyze(request);
    }

    @Test
    void validate_shouldBuildRequestAndAskTheGateway() {

        SolverValidationReport expectedReport =
            new SolverValidationReport("GREEDY", true, List.of(), List.of(), null);

        when(requestBuilder.build(context))
            .thenReturn(request);

        when(solverClient.validate(request))
            .thenReturn(expectedReport);

        assertThat(service.validate(context))
            .isSameAs(expectedReport);
    }

    // ================= REQUEST =================

    @Test
    void request_shouldReturnBuiltRequestWithoutCallingClient() {

        when(requestBuilder.build(context))
            .thenReturn(request);

        RoutingRequest result =
            service.buildRequest(context);

        assertThat(result)
            .isSameAs(request);

        verify(requestBuilder).build(context);

        verifyNoInteractions(solverClient);
    }

    // ================= ERRORS =================

    @Test
    void solve_shouldPropagateSolverClientException() {

        RuntimeException expectedException =
            new RuntimeException("Solver unavailable");

        when(requestBuilder.build(context))
            .thenReturn(request);

        when(solverClient.solve(request))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> service.solve(context)
        );

        assertThat(exception)
            .isSameAs(expectedException);
    }

    @Test
    void analyze_shouldPropagateSolverClientException() {

        RuntimeException expectedException =
            new RuntimeException("Analysis unavailable");

        when(requestBuilder.build(context))
            .thenReturn(request);

        when(solverClient.analyze(request))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> service.analyze(context)
        );

        assertThat(exception)
            .isSameAs(expectedException);
    }

    @Test
    void solve_shouldNotCallClientWhenRequestBuilderFails() {

        RuntimeException expectedException =
            new RuntimeException("Invalid routing context");

        when(requestBuilder.build(context))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> service.solve(context)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verifyNoInteractions(solverClient);
    }
}