package com.delivera.data.fms.service.matrix;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.delivera.data.fms.dto.solver.info.MatrixType;

class MatrixFactoryTest {

    private MatrixFactory factory;

    private MatrixStrategy haversineStrategy;
    private MatrixStrategy euclideanStrategy;

    @BeforeEach
    void setup() {

        haversineStrategy = mock(MatrixStrategy.class);
        euclideanStrategy = mock(MatrixStrategy.class);

        when(haversineStrategy.getType())
            .thenReturn(MatrixType.HAVERSINE);

        when(euclideanStrategy.getType())
            .thenReturn(MatrixType.EUCLIDEAN);

        factory = new MatrixFactory(
            List.of(haversineStrategy, euclideanStrategy)
        );
    }

    // ================= GET =================

    @Test
    void get_shouldReturnHaversineStrategy() {

        MatrixStrategy result =
            factory.get(MatrixType.HAVERSINE);

        assertThat(result)
            .isSameAs(haversineStrategy);
    }

    @Test
    void get_shouldReturnEuclideanStrategy() {

        MatrixStrategy result =
            factory.get(MatrixType.EUCLIDEAN);

        assertThat(result)
            .isSameAs(euclideanStrategy);
    }

    @Test
    void get_shouldThrowWhenTypeIsNull() {

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> factory.get(null)
        );

        assertThat(exception.getMessage())
            .contains("No MatrixStrategy registered");
    }

    // ================= REGISTRATION =================

    @Test
    void constructor_shouldRejectDuplicateStrategies() {

        MatrixStrategy duplicate = mock(MatrixStrategy.class);

        when(duplicate.getType())
            .thenReturn(MatrixType.HAVERSINE);

        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> new MatrixFactory(
                List.of(haversineStrategy, duplicate)
            )
        );

        assertThat(exception.getMessage())
            .contains("Duplicate key");
    }

    @Test
    void get_shouldThrowWhenStrategyIsNotRegistered() {

        MatrixFactory emptyFactory =
            new MatrixFactory(List.of());

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> emptyFactory.get(MatrixType.HAVERSINE)
        );

        assertThat(exception.getMessage())
            .contains("No MatrixStrategy registered");
    }
}