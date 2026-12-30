package com.delivera.fms.routing.controller;

import com.delivera.fms.routing.config.OpenApiExamples;
import com.delivera.fms.routing.dto.DepotDto;
import com.delivera.fms.routing.dto.RoutingRequest;
import com.delivera.fms.routing.dto.RoutingResponse;
import com.delivera.fms.routing.dto.ValidationReport;
import com.delivera.fms.routing.service.EngineDispatcher;
import com.delivera.fms.routing.service.SolverValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/fms/routing")
@Tag(name = "Routing", description = "Vehicle route solving")
public class RoutingController {

    private final EngineDispatcher engineDispatcher;
    private final SolverValidator solverValidator;

    public RoutingController(EngineDispatcher engineDispatcher, SolverValidator solverValidator) {
        this.engineDispatcher = engineDispatcher;
        this.solverValidator = solverValidator;
    }

    @Operation(summary = "Solve a routing problem",
            description = "Solves a multi-depot capacitated vehicle routing problem (MD-CVRP) " +
                    "with the solver specified in the request. " +
                    "Returns the optimised routes with their vehicles, stops, distances and loads. " +
                    "Solver parameters not sent are filled in with the default values " +
                    "declared in its metadata.")
    @ApiResponse(responseCode = "200", description = "Problem solved successfully",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = RoutingResponse.class),
                    examples = @ExampleObject(
                            name = "MD-CVRP solution (instance p01)",
                            description = "Actual solution of instance p01 (4 depots, 50 customers) with the GREEDY solver",
                            value = OpenApiExamples.ROUTING_RESPONSE)))
    @ApiResponse(responseCode = "422", description = "The solver cannot solve the problem as sent "
            + "(invalid parameters, a customer above every vehicle's capacity...). The body is the same "
            + "report POST /validate returns",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ValidationReport.class)))
    @PostMapping("/solve")
    public ResponseEntity<RoutingResponse> solve(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = RoutingRequest.class),
                            examples = {
                                    @ExampleObject(
                                            name = "MD-CVRP (2 depots, 5 customers)",
                                            description = "Ready-to-run instance: 7x7 matrix consistent with the node indices",
                                            value = OpenApiExamples.SOLVE_REQUEST),
                                    @ExampleObject(
                                            name = "MD-CVRP with solver parameters",
                                            description = "Same instance with maximum duration and service times, solved by the genetic engine with its own parameters",
                                            value = OpenApiExamples.SOLVE_REQUEST_TUNED)}))
            @Valid @RequestBody RoutingRequest request) {
        validateConsistency(request);
        solverValidator.requireSolvable(request);
        RoutingResponse response = engineDispatcher.dispatch(request);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Check whether a solver can solve a problem, without solving it",
            description = "Checks the parameters against the solver's metadata and the fleet capacity, and "
                    + "adds the engine's own analysis when it offers one (today QISKIT and DWAVE). Errors "
                    + "mean the solver cannot run the problem as sent, and POST /solve would answer 422 "
                    + "with this same report; warnings do not prevent it. Answers 200 whatever the verdict.")
    @ApiResponse(responseCode = "200", description = "Verdict, with errors and warnings",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ValidationReport.class)))
    @ApiResponse(responseCode = "400", description = "Malformed request: inconsistent matrix or indices")
    @ApiResponse(responseCode = "404", description = "Solver not registered or switched off")
    @PostMapping("/validate")
    public ResponseEntity<ValidationReport> validate(@Valid @RequestBody RoutingRequest request) {
        validateConsistency(request);
        return ResponseEntity.ok(solverValidator.validate(request, true));
    }

    @Operation(summary = "Analyse a routing problem without solving it",
            description = "Asks the solver's engine for its previous analysis of the problem, without " +
                    "solving it. Only solvers whose engine declares an analysis offer it (today QISKIT and " +
                    "DWAVE, whose analysis is the quantum engine's initial viability filter); for the rest " +
                    "it returns 400. The engine's answer is returned untouched.")
    @ApiResponse(responseCode = "200", description = "Analysis returned by the engine")
    @PostMapping("/analyze")
    public ResponseEntity<Map<String, Object>> analyze(@Valid @RequestBody RoutingRequest request) {
        validateConsistency(request);
        return ResponseEntity.ok(engineDispatcher.analyze(request));
    }

    private void validateConsistency(RoutingRequest request) {
        int expectedSize = request.depots().size() + request.customers().size();
        double[][] matrix = request.distanceMatrix();

        if (matrix.length != expectedSize) {
            throw new IllegalArgumentException(
                    "Distance matrix rows (" + matrix.length + ") must equal depots + customers (" + expectedSize + ")");
        }
        for (int i = 0; i < matrix.length; i++) {
            if (matrix[i].length != expectedSize) {
                throw new IllegalArgumentException(
                        "Distance matrix column " + i + " size (" + matrix[i].length + ") must equal " + expectedSize);
            }
        }

        Set<Integer> indices = request.depots().stream()
                .map(DepotDto::matrixIndex)
                .collect(Collectors.toSet());
        for (var c : request.customers()) {
            if (!indices.add(c.matrixIndex())) {
                throw new IllegalArgumentException("Duplicate matrixIndex found: " + c.matrixIndex());
            }
        }
        for (int idx : indices) {
            if (idx < 0 || idx >= expectedSize) {
                throw new IllegalArgumentException("matrixIndex out of range: " + idx);
            }
        }

        if (request.vehicles() != null) {
            Set<String> depotIds = request.depots().stream()
                    .map(d -> d.id())
                    .collect(Collectors.toSet());
            for (var v : request.vehicles()) {
                if (!depotIds.contains(v.startDepotId())) {
                    throw new IllegalArgumentException("Vehicle " + v.id() + " references unknown depot: " + v.startDepotId());
                }
            }
        }
    }
}
