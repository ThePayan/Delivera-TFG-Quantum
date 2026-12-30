package com.delivera.data.fms.service.solver;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;

@Component
public class RoutingRequestBuilder {

    public RoutingRequest build(RoutingContext context) {
        return new RoutingRequest(
            UUID.randomUUID().toString(),
            context.getDepots(),
            context.getCustomers(),
            context.getVehicles(),
            context.getMatrix(),
            context.getSolverType(),
            context.getParameters()
        );
    }
}
