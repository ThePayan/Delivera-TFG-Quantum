package com.delivera.data.fms.service.dataProvider;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.context.RoutingSource;

public interface RoutingContextProvider {

    RoutingSource source();

    RoutingContext enrich(RoutingContext context);

    void validate(RoutingContext context) throws IllegalArgumentException;

}
