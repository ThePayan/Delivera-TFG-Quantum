package com.delivera.data.fms.service.solver;


import java.util.Map;

import org.springframework.stereotype.Service;

import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FmsSolverService {
    private final RoutingRequestBuilder requestBuilder;

    private final SolverClient solverClient;


    public RoutingResponse solve(RoutingContext context) {
        RoutingRequest request = requestBuilder.build(context);

        return solverClient.solve(request);

    }

    public  Map<String, Object> analyze(RoutingContext context) {
        RoutingRequest request = requestBuilder.build(context);

        return solverClient.analyze(request);
    }

    public SolverValidationReport validate(RoutingContext context) {
        return solverClient.validate(requestBuilder.build(context));
    }

    public RoutingRequest buildRequest(RoutingContext context) {
        return requestBuilder.build(context);
    }

}
