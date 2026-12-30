package com.delivera.data.fms.service.matrix;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.info.MatrixType;

class EuclideanDistanceMatrixStrategyTest {

    private EuclideanDistanceMatrixStrategy strategy;

    @BeforeEach
    void setup() {
        strategy = new EuclideanDistanceMatrixStrategy();
    }

    @Test
    void getType_shouldReturnEuclidean() {

        assertThat(strategy.getType())
            .isEqualTo(MatrixType.EUCLIDEAN);
    }

    @Test
    void build_shouldCalculateKnownDistance() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 0.0, 0.0, 0),
            new DepotDto("D2", 3.0, 4.0, 1)
        );

        double[][] matrix = strategy.build(coordinates);

        MatrixTestHelper.assertDimensions(matrix, 2);
        MatrixTestHelper.assertZeroDiagonal(matrix);
        MatrixTestHelper.assertSymmetric(matrix);

        assertThat(matrix[0][1])
            .isEqualTo(5.0);
    }

    @Test
    void build_shouldCalculateMultipleDistances() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 0.0, 0.0, 0),
            new DepotDto("D2", 3.0, 4.0, 1),
            new DepotDto("D3", 6.0, 8.0, 2)
        );

        double[][] matrix = strategy.build(coordinates);

        double[][] expected = {
            {0.0, 5.0, 10.0},
            {5.0, 0.0, 5.0},
            {10.0, 5.0, 0.0}
        };

        MatrixTestHelper.assertMatrixEquals(
            matrix,
            expected
        );
    }

    @Test
    void build_shouldReturnZeroForSameCoordinates() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 10.0, 20.0, 0),
            new DepotDto("D2", 10.0, 20.0, 1)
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
    void build_shouldHandleNegativeCoordinates() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", -3.0, -4.0, 0),
            new DepotDto("D2", 0.0, 0.0, 1)
        );

        double[][] matrix = strategy.build(coordinates);

        assertThat(matrix[0][1])
            .isEqualTo(5.0);

        assertThat(matrix[1][0])
            .isEqualTo(5.0);
    }
}