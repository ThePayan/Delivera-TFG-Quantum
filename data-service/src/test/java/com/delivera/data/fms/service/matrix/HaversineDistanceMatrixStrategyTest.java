package com.delivera.data.fms.service.matrix;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.info.MatrixType;

class HaversineDistanceMatrixStrategyTest {

    private HaversineDistanceMatrixStrategy strategy;

    @BeforeEach
    void setup() {
        strategy = new HaversineDistanceMatrixStrategy();
    }

    @Test
    void getType_shouldReturnHaversine() {

        assertThat(strategy.getType())
            .isEqualTo(MatrixType.HAVERSINE);
    }

    @Test
    void build_shouldCalculateKnownDistance() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("MADRID", 40.4168, -3.7038, 0),
            new DepotDto("SEVILLA", 37.3891, -5.9845, 1)
        );

        double[][] matrix = strategy.build(coordinates);

        MatrixTestHelper.assertDimensions(matrix, 2);
        MatrixTestHelper.assertZeroDiagonal(matrix);
        MatrixTestHelper.assertSymmetric(matrix);

        // Distancia aproximada en línea recta: 390 km
        assertThat(matrix[0][1])
            .isCloseTo(390.0, offset(5.0));
    }

    @Test
    void build_shouldReturnZeroForSameCoordinates() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.4168, -3.7038, 0),
            new DepotDto("D2", 40.4168, -3.7038, 1)
        );

        double[][] matrix = strategy.build(coordinates);

        MatrixTestHelper.assertMatrixEquals(
            matrix,
            new double[][] {
                {0.0, 0.0},
                {0.0, 0.0}
            }
        );
    }

    @Test
    void build_shouldHandleMultipleCoordinates() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("MADRID", 40.4168, -3.7038, 0),
            new DepotDto("SEVILLA", 37.3891, -5.9845, 1),
            new DepotDto("BARCELONA", 41.3874, 2.1686, 2)
        );

        double[][] matrix = strategy.build(coordinates);

        MatrixTestHelper.assertDimensions(matrix, 3);
        MatrixTestHelper.assertZeroDiagonal(matrix);
        MatrixTestHelper.assertSymmetric(matrix);

        assertThat(matrix[0][1])
            .isCloseTo(390.0, offset(5.0));

        assertThat(matrix[0][2])
            .isCloseTo(505.0, offset(5.0));
    }
}