package com.delivera.data.fms.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.delivera.data.fms.dto.solver.request.RoutingRequest;

public final class RoutingRequestAssertions {

    private RoutingRequestAssertions() {}

    public static void assertEquivalent(
        RoutingRequest legacy,
        RoutingRequest modern,
        boolean compareMatrix
    ) {

        assertThat(modern.depots())
            .isEqualTo(legacy.depots());

        assertThat(modern.customers())
            .isEqualTo(legacy.customers());

        assertThat(modern.vehicles())
            .isEqualTo(legacy.vehicles());

        assertThat(modern.solverType())
            .isEqualTo(legacy.solverType());

        if (compareMatrix) {
            assertMatrixEquals(
                legacy.distanceMatrix(),
                modern.distanceMatrix()
            );
        }
    }

    private static void assertMatrixEquals(
        double[][] expected,
        double[][] actual
    ) {

        assertThat(actual.length)
            .isEqualTo(expected.length);

        for (int i = 0; i < expected.length; i++) {
            assertThat(actual[i])
                .containsExactly(expected[i]);
        }
    }
}