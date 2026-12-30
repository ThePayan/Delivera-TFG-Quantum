package com.delivera.data.fms.service.matrix;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.info.MatrixType;

@ExtendWith(MockitoExtension.class)
class MatrixContextEnricherTest {

    @Mock
    private MatrixFactory matrixFactory;

    @Mock
    private MatrixStrategy matrixStrategy;

    @InjectMocks
    private MatrixContextEnricher enricher;

    private RoutingContext context;

    @BeforeEach
    void setup() {

        context = RoutingContext.builder()
            .depots(List.of(
                new DepotDto("D1", 40.0, -3.0, 0),
                new DepotDto("D2", 41.0, -4.0, 1)
            ))
            .customers(List.of(
                new CustomerDto("C1", 1, 40.1, -3.1, 2),
                new CustomerDto("C2", 1, 41.1, -4.1, 3)
            ))
            .matrixType(MatrixType.HAVERSINE)
            .buildMatrix(true)
            .build();
    }

    // ================= DISABLED =================

    @Test
    void enrich_shouldSkipMatrixWhenDisabled() {

        // ARRANGE
        context.setBuildMatrix(false);

        // ACT
        RoutingContext result = enricher.enrich(context);

        // ASSERT
        assertThat(result).isSameAs(context);
        assertThat(result.getMatrix()).isNull();

        verifyNoInteractions(matrixFactory, matrixStrategy);
    }

    // ================= BUILD MATRIX =================

    @Test
    void enrich_shouldBuildMatrix() {

        // ARRANGE
        double[][] expectedMatrix = {
            {0, 1, 2, 3},
            {1, 0, 4, 5},
            {2, 4, 0, 6},
            {3, 5, 6, 0}
        };

        when(matrixFactory.get(MatrixType.HAVERSINE))
            .thenReturn(matrixStrategy);

        when(matrixStrategy.build(anyList()))
            .thenReturn(expectedMatrix);

        // ACT
        RoutingContext result = enricher.enrich(context);

        // ASSERT
        assertThat(result).isSameAs(context);

        assertThat(result.getMatrix())
            .isSameAs(expectedMatrix);

        verify(matrixFactory).get(MatrixType.HAVERSINE);

        verify(matrixStrategy).build(anyList());
    }

    @Test
    void enrich_shouldFailWhenDepotsAreNull() {

        // ARRANGE
        context.setDepots(null);

        // ACT
        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> enricher.enrich(context)
        );

        // ASSERT
        assertThat(exception.getMessage())
            .contains("routing context data is not initialized");

        verifyNoInteractions(matrixFactory, matrixStrategy);
    }

    @Test
    void enrich_shouldFailWhenCustomersAreNull() {

        // ARRANGE
        context.setCustomers(null);

        // ACT
        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> enricher.enrich(context)
        );

        // ASSERT
        assertThat(exception.getMessage())
            .contains("routing context data is not initialized");

        verifyNoInteractions(matrixFactory, matrixStrategy);
    }

    // ================= COORDINATE ORDER =================

    @Test
    void enrich_shouldPlaceDepotsBeforeCustomers() {

        // ARRANGE
        when(matrixFactory.get(MatrixType.HAVERSINE))
            .thenReturn(matrixStrategy);

        when(matrixStrategy.build(anyList()))
            .thenReturn(new double[4][4]);

        // ACT
        enricher.enrich(context);

        // CAPTURE
        @SuppressWarnings({"unchecked", "rawtypes"})
        ArgumentCaptor<List<Coordinates>> captor =
            ArgumentCaptor.forClass((Class) List.class);

        verify(matrixStrategy).build(captor.capture());

        List<Coordinates> coordinates = captor.getValue();

        // ASSERT
        assertThat(coordinates).hasSize(4);

        assertThat(coordinates.get(0))
            .isSameAs(context.getDepots().get(0));

        assertThat(coordinates.get(1))
            .isSameAs(context.getDepots().get(1));

        assertThat(coordinates.get(2))
            .isSameAs(context.getCustomers().get(0));

        assertThat(coordinates.get(3))
            .isSameAs(context.getCustomers().get(1));
    }

    // ================= EMPTY DATA =================

    @Test
    void enrich_shouldHandleEmptyNodes() {

        // ARRANGE
        context.setDepots(List.of());
        context.setCustomers(List.of());

        double[][] emptyMatrix = new double[0][0];

        when(matrixFactory.get(MatrixType.HAVERSINE))
            .thenReturn(matrixStrategy);

        when(matrixStrategy.build(anyList()))
            .thenReturn(emptyMatrix);

        // ACT
        RoutingContext result = enricher.enrich(context);

        // ASSERT
        assertThat(result.getMatrix())
            .isSameAs(emptyMatrix);

        verify(matrixStrategy).build(List.of());
    }

    // ================= MATRIX TYPE =================

    @Test
    void enrich_shouldUseEuclideanStrategy() {

        // ARRANGE
        context.setMatrixType(MatrixType.EUCLIDEAN);

        double[][] expectedMatrix = new double[4][4];

        when(matrixFactory.get(MatrixType.EUCLIDEAN))
            .thenReturn(matrixStrategy);

        when(matrixStrategy.build(anyList()))
            .thenReturn(expectedMatrix);

        // ACT
        RoutingContext result = enricher.enrich(context);

        // ASSERT
        assertThat(result.getMatrix())
            .isSameAs(expectedMatrix);

        verify(matrixFactory).get(MatrixType.EUCLIDEAN);
    }

    // ================= INVALID CONFIGURATION =================

   @Test
    void enrich_shouldFailWhenMatrixTypeIsMissing() {

        // ARRANGE
        context.setMatrixType(null);

        // ACT
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> enricher.enrich(context)
        );

        // ASSERT
        assertThat(exception.getMessage())
            .contains("MatrixType is required");

        verifyNoInteractions(matrixFactory, matrixStrategy);
    }
}