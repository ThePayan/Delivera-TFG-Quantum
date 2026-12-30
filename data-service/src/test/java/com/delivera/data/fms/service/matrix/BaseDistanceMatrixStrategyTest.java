package com.delivera.data.fms.service.matrix;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.delivera.data.fms.dto.solver.data.Coordinates;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.info.MatrixType;

class BaseDistanceMatrixStrategyTest {

    private BaseDistanceMatrixStrategy strategy;

    @BeforeEach
    void setup() {

        strategy = new BaseDistanceMatrixStrategy() {

            @Override
            protected double distance(
                Coordinates from,
                Coordinates to
            ) {
                return Math.abs(
                    from.getLat() - to.getLat()
                );
            }        

            @Override
            public MatrixType getType() {
                return null;
            }};
    }

    @Test
    void build_shouldReturnEmptyMatrixWhenNoCoordinates() {

        double[][] matrix =
            strategy.build(List.of());

        MatrixTestHelper.assertDimensions(matrix,0);
    }

    @Test
    void build_shouldReturnZeroForSingleCoordinate() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.0, -3.0, 0)
        );

        double[][] matrix =
            strategy.build(coordinates);

        MatrixTestHelper.assertDimensions(matrix,1);
        assertThat(matrix[0]).containsExactly(0.0);
    }

    @Test
    void build_shouldCreateCorrectMatrixDimensions() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 41.0, -4.0, 1),
            new DepotDto("D3", 42.0, -5.0, 2)
        );

        double[][] matrix =
            strategy.build(coordinates);

        MatrixTestHelper.assertDimensions(matrix,3);

        for (double[] row : matrix) {
            assertThat(row).hasSize(3);
        }
    }

    @Test
    void build_shouldCalculateDistancesCorrectly() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 43.0, -4.0, 1),
            new DepotDto("D3", 45.0, -5.0, 2)
        );

        double[][] matrix =
            strategy.build(coordinates);

        assertThat(matrix[0]).containsExactly(
            0.0, 3.0, 5.0
        );

        assertThat(matrix[1]).containsExactly(
            3.0, 0.0, 2.0
        );

        assertThat(matrix[2]).containsExactly(
            5.0, 2.0, 0.0
        );
    }

    @Test
    void build_shouldHaveZeroDiagonal() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 41.0, -4.0, 1),
            new DepotDto("D3", 42.0, -5.0, 2)
        );

        double[][] matrix =
            strategy.build(coordinates);

        for (int i = 0; i < matrix.length; i++) {
            assertThat(matrix[i][i]).isZero();
        }
    }

    @Test
    void build_shouldBeSymmetricForSymmetricDistanceFunction() {

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 41.0, -4.0, 1),
            new DepotDto("D3", 42.0, -5.0, 2)
        );

        double[][] matrix =
            strategy.build(coordinates);

        for (int i = 0; i < matrix.length; i++) {
            for (int j = 0; j < matrix.length; j++) {
                assertThat(matrix[i][j])
                    .isEqualTo(matrix[j][i]);
            }
        }
    }

    @Test
    void build_shouldSupportAsymmetricCosts() {

        BaseDistanceMatrixStrategy asymmetricStrategy =
            new BaseDistanceMatrixStrategy() {

                @Override
                protected double distance(
                    Coordinates from,
                    Coordinates to
                ) {
                    return to.getLat() - from.getLat();
                }

                @Override
                public MatrixType getType() {
                   return null;
                }
            };

        List<Coordinates> coordinates = List.of(
            new DepotDto("D1", 40.0, -3.0, 0),
            new DepotDto("D2", 42.0, -4.0, 1)
        );

        double[][] matrix =
            asymmetricStrategy.build(coordinates);

        assertThat(matrix[0][1]).isEqualTo(2.0);
        assertThat(matrix[1][0]).isEqualTo(-2.0);
    }

}