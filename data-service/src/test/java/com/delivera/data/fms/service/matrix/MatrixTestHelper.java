package com.delivera.data.fms.service.matrix;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

public final class MatrixTestHelper {

    private MatrixTestHelper() {}

    public static void assertDimensions(
        double[][] matrix,
        int expectedSize
    ) {
        assertThat(matrix).isNotNull();

        assertThat(matrix.length)
            .isEqualTo(expectedSize);

        for (int i = 0; i < matrix.length; i++) {
            assertThat(matrix[i])
                .as("Matrix row %d", i)
                .isNotNull();

            assertThat(matrix[i].length)
                .as("Matrix row %d length", i)
                .isEqualTo(expectedSize);
        }
    }

    public static void assertZeroDiagonal(
        double[][] matrix
    ) {
        assertDimensions(matrix, matrix.length);

        for (int i = 0; i < matrix.length; i++) {
            assertThat(matrix[i][i])
                .as("Diagonal at [%d][%d]", i, i)
                .isZero();
        }
    }

    public static void assertSymmetric(
        double[][] matrix
    ) {
        assertDimensions(matrix, matrix.length);

        for (int i = 0; i < matrix.length; i++) {
            for (int j = i + 1; j < matrix.length; j++) {
                assertThat(matrix[i][j])
                    .as("Symmetry at [%d][%d]", i, j)
                    .isEqualTo(matrix[j][i]);
            }
        }
    }

    public static void assertMatrixEquals(
        double[][] actual,
        double[][] expected
    ) {
        assertDimensions(actual, expected.length);
        assertDimensions(expected, expected.length);

        for (int i = 0; i < expected.length; i++) {
            for (int j = 0; j < expected.length; j++) {
                assertThat(actual[i][j])
                    .as("Matrix value at [%d][%d]", i, j)
                    .isEqualTo(expected[i][j]);
            }
        }
    }

    public static void assertMatrixCloseTo(
        double[][] actual,
        double[][] expected,
        double tolerance
    ) {
        assertDimensions(actual, expected.length);
        assertDimensions(expected, expected.length);

        for (int i = 0; i < expected.length; i++) {
            for (int j = 0; j < expected.length; j++) {
                assertThat(actual[i][j])
                    .as("Matrix value at [%d][%d]", i, j)
                    .isCloseTo(
                        expected[i][j],
                        offset(tolerance)
                    );
            }
        }
    }
}