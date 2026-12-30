package com.delivera.data.fms.service.dataProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.delivera.data.fms.dto.solver.context.RoutingSource;

class RoutingContextProviderFactoryTest {

    private RoutingContextProviderFactory factory;

    private RoutingContextProvider companyProvider;
    private RoutingContextProvider benchmarkProvider;

    @BeforeEach
    void setup() {

        companyProvider = mock(RoutingContextProvider.class);
        benchmarkProvider = mock(RoutingContextProvider.class);

        when(companyProvider.source())
            .thenReturn(RoutingSource.COMPANY);

        when(benchmarkProvider.source())
            .thenReturn(RoutingSource.BENCHMARK);

        factory = new RoutingContextProviderFactory(
            List.of(companyProvider, benchmarkProvider)
        );
    }

    // ================= GET =================

    @Test
    void get_shouldReturnCompanyProvider() {

        RoutingContextProvider result =
            factory.get(RoutingSource.COMPANY);

        assertThat(result)
            .isSameAs(companyProvider);
    }

    @Test
    void get_shouldReturnBenchmarkProvider() {

        RoutingContextProvider result =
            factory.get(RoutingSource.BENCHMARK);

        assertThat(result)
            .isSameAs(benchmarkProvider);
    }

    @Test
    void get_shouldThrowWhenSourceIsNull() {

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> factory.get(null)
        );

        assertThat(exception.getMessage())
            .contains("No RoutingSource registered for type: null");
    }

    // ================= REGISTRATION =================

    @Test
    void constructor_shouldRejectDuplicateProviders() {

        RoutingContextProvider duplicate =
            mock(RoutingContextProvider.class);

        when(duplicate.source())
            .thenReturn(RoutingSource.COMPANY);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> new RoutingContextProviderFactory(
                List.of(companyProvider, duplicate)
            )
        );

        assertThat(exception.getMessage())
            .contains("Duplicate key");
    }

    @Test
    void get_shouldThrowWhenProviderIsNotRegistered() {

        RoutingContextProviderFactory emptyFactory =
            new RoutingContextProviderFactory(List.of());

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> emptyFactory.get(RoutingSource.COMPANY)
        );

        assertThat(exception.getMessage())
            .contains("No RoutingSource registered for type: COMPANY");
    }
}