package com.delivera.data.fms.service.dataProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;
import com.delivera.data.fms.dto.solver.context.RoutingStage;

@ExtendWith(MockitoExtension.class)
class RoutingContextEnricherTest {

    @Mock
    private RoutingContextProviderFactory factory;

    @Mock
    private RoutingContextProvider companyProvider;

    @Mock
    private RoutingContextProvider benchmarkProvider;

    @InjectMocks
    private RoutingContextEnricher enricher;

    private RoutingContext companyContext;
    private RoutingContext benchmarkContext;

    @BeforeEach
    void setup() {

        companyContext = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .build();

        benchmarkContext = RoutingContext.builder()
            .source(RoutingSource.BENCHMARK)
            .stage(RoutingStage.ALL)
            .build();
    }

    // ================= COMPANY =================

    @Test
    void enrich_shouldSelectCompanyProvider() {

        when(factory.get(RoutingSource.COMPANY))
            .thenReturn(companyProvider);

        when(companyProvider.enrich(companyContext))
            .thenReturn(companyContext);

        RoutingContext result =
            enricher.enrich(companyContext);

        assertThat(result).isSameAs(companyContext);

        verify(factory).get(RoutingSource.COMPANY);

        verify(companyProvider).validate(companyContext);

        verify(companyProvider).enrich(companyContext);

        verifyNoInteractions(benchmarkProvider);
    }

    // ================= BENCHMARK =================

    @Test
    void enrich_shouldSelectBenchmarkProvider() {

        when(factory.get(RoutingSource.BENCHMARK))
            .thenReturn(benchmarkProvider);

        when(benchmarkProvider.enrich(benchmarkContext))
            .thenReturn(benchmarkContext);

        RoutingContext result =
            enricher.enrich(benchmarkContext);

        assertThat(result).isSameAs(benchmarkContext);

        verify(factory).get(RoutingSource.BENCHMARK);

        verify(benchmarkProvider).validate(benchmarkContext);

        verify(benchmarkProvider).enrich(benchmarkContext);

        verifyNoInteractions(companyProvider);
    }

    // ================= EXECUTION ORDER =================

    @Test
    void enrich_shouldValidateBeforeEnriching() {

        when(factory.get(RoutingSource.COMPANY))
            .thenReturn(companyProvider);

        enricher.enrich(companyContext);

        InOrder inOrder = inOrder(factory, companyProvider);

        inOrder.verify(factory)
            .get(RoutingSource.COMPANY);

        inOrder.verify(companyProvider)
            .validate(companyContext);

        inOrder.verify(companyProvider)
            .enrich(companyContext);
    }

    // ================= VALIDATION FAILURE =================

    @Test
    void enrich_shouldNotEnrichWhenValidationFails() {

        when(factory.get(RoutingSource.COMPANY))
            .thenReturn(companyProvider);

        IllegalArgumentException expectedException =
            new IllegalArgumentException(
                "COMPANY ID IS REQUIRED"
            );

        doThrow(expectedException)
            .when(companyProvider)
            .validate(companyContext);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> enricher.enrich(companyContext)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verify(companyProvider).validate(companyContext);

        verify(companyProvider, never())
            .enrich(any());

        verifyNoInteractions(benchmarkProvider);
    }

    // ================= FACTORY FAILURE =================

    @Test
    void enrich_shouldPropagateFactoryException() {

        IllegalArgumentException expectedException =
            new IllegalArgumentException(
                "No RoutingSource registered for type: COMPANY"
            );

        when(factory.get(RoutingSource.COMPANY))
            .thenThrow(expectedException);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> enricher.enrich(companyContext)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verify(factory).get(RoutingSource.COMPANY);

        verifyNoInteractions(
            companyProvider,
            benchmarkProvider
        );
    }

    // ================= NULL SOURCE =================

    @Test
    void enrich_shouldPropagateExceptionWhenSourceIsNull() {

        RoutingContext context =
            RoutingContext.builder().build();

        IllegalArgumentException expectedException =
            new IllegalArgumentException(
                "No RoutingSource registered for type: null"
            );

        when(factory.get(null))
            .thenThrow(expectedException);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> enricher.enrich(context)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verify(factory).get(null);

        verifyNoInteractions(
            companyProvider,
            benchmarkProvider
        );
    }

    // ================= PROVIDER FAILURE =================

    @Test
    void enrich_shouldPropagateProviderException() {

        when(factory.get(RoutingSource.COMPANY))
            .thenReturn(companyProvider);

        RuntimeException expectedException =
            new RuntimeException("Error loading company data");

        when(companyProvider.enrich(companyContext))
            .thenThrow(expectedException);

        RuntimeException exception = assertThrows(
            RuntimeException.class,
            () -> enricher.enrich(companyContext)
        );

        assertThat(exception)
            .isSameAs(expectedException);

        verify(companyProvider).validate(companyContext);

        verify(companyProvider).enrich(companyContext);
    }

    // ================= RETURN VALUE =================

    @Test
    void enrich_shouldReturnEnrichedContext() {

        when(factory.get(RoutingSource.COMPANY))
            .thenReturn(companyProvider);

        RoutingContext enrichedContext = RoutingContext.builder()
            .source(RoutingSource.COMPANY)
            .stage(RoutingStage.ALL)
            .build();

        when(companyProvider.enrich(companyContext))
            .thenReturn(enrichedContext);

        RoutingContext result =
            enricher.enrich(companyContext);

        assertThat(result)
            .isSameAs(enrichedContext);

        assertThat(result)
            .isNotSameAs(companyContext);
    }
}