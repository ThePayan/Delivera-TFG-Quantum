package com.delivera.data.fms.dto.solver.context;


import java.time.Instant;

public final class RoutingConstants {

    private RoutingConstants() {}

    public static final Instant MIN_DATE =
        Instant.parse("1900-01-01T00:00:00Z");

    public static final Instant MAX_DATE =
        Instant.parse("9999-12-31T23:59:59Z");

}
