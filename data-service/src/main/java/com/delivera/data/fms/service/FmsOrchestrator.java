package com.delivera.data.fms.service;

import java.util.Map;

import org.springframework.stereotype.Service;

import com.delivera.data.fms.dto.solver.cluster.ClusterConfig;
import com.delivera.data.fms.dto.solver.cluster.DbscanResult;
import com.delivera.data.fms.dto.solver.context.RoutingContext;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.delivera.data.fms.service.dataProvider.RoutingContextEnricher;
import com.delivera.data.fms.service.matrix.MatrixContextEnricher;
import com.delivera.data.fms.service.solver.FmsClusterService;
import com.delivera.data.fms.service.solver.FmsSolverService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FmsOrchestrator {

    private final RoutingContextEnricher dataProvider;

    private final MatrixContextEnricher matrixBuilder;

    private final FmsClusterService cluster;

    private final FmsSolverService solver;

    public RoutingContext enrichContext(RoutingContext context) {
        context = dataProvider.enrich(context);

        context = matrixBuilder.enrich(context);

        return context;

    }

    public RoutingRequest fetchData(RoutingContext context) {
        context = enrichContext(context);

        return solver.buildRequest(context);

    }

    public RoutingResponse executeSolver(RoutingContext context) {

        context = enrichContext(context);

        return solver.solve(context);
    }

    public DbscanResult executeCluster(ClusterConfig config, RoutingContext context) {
        
        context = enrichContext(context);

        return cluster.cluster(config, context);
    }


    public Map<String, Object> analyze(RoutingContext context) {
        
        context = enrichContext(context);

        return solver.analyze(context);
    }


    public SolverValidationReport validate(RoutingContext context) {

        context = enrichContext(context);

        return solver.validate(context);
    }

}
