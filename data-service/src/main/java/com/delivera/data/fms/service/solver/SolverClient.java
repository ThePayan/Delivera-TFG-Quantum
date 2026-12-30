package com.delivera.data.fms.service.solver;

import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import com.delivera.client.core.SmartMicroserviceClient;
import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.Instance.InstanceDetail;
import com.delivera.data.fms.dto.solver.info.SolverCatalog;
import com.delivera.data.fms.dto.solver.request.RoutingRequest;
import com.delivera.data.fms.dto.solver.request.RoutingResponse;

import com.delivera.client.exception.ClientException;
import com.delivera.data.fms.dto.solver.validation.SolverValidationReport;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SolverClient {

    @Value("${app.fms.routing.base-url}")
    private String fmsRoutingBaseUrl;

    private final SmartMicroserviceClient client;

    private final ObjectMapper objectMapper;

    private final Integer SOLVER_TIMEOUT = 150_000;

    private final Integer QUANTUM_TIMEOUT = 300_000;

    private final Integer INFO_TIMEOUT = 5_000;

    private final Set<TypeSolver> specialSolvers = Set.of(TypeSolver.DWAVE, TypeSolver.QISKIT);

    private final Integer RETRIES = 3;


    public SolverCatalog getSolverCatalog(boolean includeStatus) {
        return client.request()
        .url(fmsRoutingBaseUrl +"/api/v1/fms/solvers?includeStatus="+includeStatus)
        .method(HttpMethod.GET)
        .http()
        .failOn4xx(true)
        .failOn5xx(true)
        .retry(RETRIES)
        .timeout(INFO_TIMEOUT)
        .log()
        .executeBasicRequest(SolverCatalog.class)
        .block();
        
    
    }

    public RoutingResponse solve(RoutingRequest request) {
        Integer timeout = getSolverTimeout(request);
        return client.request()
        .url(fmsRoutingBaseUrl+"/api/v1/fms/routing/solve")
        .method(HttpMethod.POST)
        .body(request)
        .http()
        // Un 4xx no es una solucion: leerlo como RoutingResponse daba una respuesta vacia.
        .failOn4xx(true)
        .failOn5xx(false)
        .retry(RETRIES)
        .timeout(timeout)
        .log()
        .executeBasicRequest(RoutingResponse.class)
        .onErrorMap(ClientException.class, this::rejectionOrSame)
        .block();
    }

    /**
     * El gateway responde 422 con un informe de validacion cuando el solver no puede
     * resolver el problema (DI-20); se convierte en un error con los motivos. Cualquier
     * otro 4xx, o un 422 sin informe (el de un motor reenviado), se deja como estaba.
     */
    private Throwable rejectionOrSame(ClientException ex) {
        if (ex.getStatus() != 422) {
            return ex;
        }
        try {
            SolverValidationReport report = objectMapper.readValue(ex.getBody(), SolverValidationReport.class);
            return report.errors() == null || report.errors().isEmpty()
                    ? ex
                    : new SolverRejectedException(report);
        } catch (JsonProcessingException | IllegalArgumentException notAReport) {
            return ex;
        }
    }
    

    /**
     * Pregunta al gateway si el solver puede resolver el problema, sin resolverlo
     * (DI-20). Siempre trae un informe; un 4xx (solver apagado, peticion mal formada)
     * es un error.
     */
    public SolverValidationReport validate(RoutingRequest request) {
        Integer timeout = getSolverTimeout(request);
        return client.request()
        .url(fmsRoutingBaseUrl+"/api/v1/fms/routing/validate")
        .method(HttpMethod.POST)
        .body(request)
        .http()
        .failOn4xx(true)
        .failOn5xx(true)
        .retry(RETRIES)
        .timeout(timeout)
        .log()
        .executeBasicRequest(SolverValidationReport.class)
        .block();
    }

    public Map<String, Object> analyze(RoutingRequest request) {
        Integer timeout = getSolverTimeout(request);
        return client.request()
        .url(fmsRoutingBaseUrl+"/api/v1/fms/routing/analyze")
        .method(HttpMethod.POST)
        .body(request)
        .http()
        .failOn4xx(false)
        .failOn5xx(false)
        .retry(RETRIES)
        .timeout(timeout)
        .log()
        .executeBasicRequest(new ParameterizedTypeReference<Map<String, Object>>() {})
        .block();
    }

    private Integer getSolverTimeout(RoutingRequest request) {
        TypeSolver solver = request.solverType();
        // TODO: WE REQUIRED PARAMS

        if (specialSolvers.contains(solver)) {
            return QUANTUM_TIMEOUT;
        }
        return SOLVER_TIMEOUT;
    }
      
    public InstanceDetail getInstanceById(String id) {
        return client.request()
        .url(fmsRoutingBaseUrl+"/api/v1/fms/instances/"+id)
        .method(HttpMethod.GET)
        .http()
        .failOn4xx(false)
        .failOn5xx(false)
        .retry(RETRIES)
        .timeout(INFO_TIMEOUT)
        .log()
        .executeBasicRequest(InstanceDetail.class)
        .block();
    }


}
