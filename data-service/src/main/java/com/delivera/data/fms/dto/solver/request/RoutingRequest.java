package com.delivera.data.fms.dto.solver.request;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

import com.delivera.data.fms.dto.solver.info.TypeSolver;
import com.delivera.data.fms.dto.solver.data.CustomerDto;
import com.delivera.data.fms.dto.solver.data.DepotDto;
import com.delivera.data.fms.dto.solver.data.VehicleProjection;

@Schema(description = "Solicitud de resolucion de un problema de ruteo de vehiculos")
public record RoutingRequest(
        @Schema(description = "Identificador unico del problema a resolver", example = "PROBLEM-001")
        @NotBlank
        String problemId,

        @ArraySchema(schema = @Schema(description = "Lista de depositos disponibles"))
        @NotEmpty
        @Valid
        List<DepotDto> depots,

        @ArraySchema(schema = @Schema(description = "Lista de clientes a atender"))
        @NotEmpty
        @Valid
        List<CustomerDto> customers,

        @ArraySchema(schema = @Schema(description = "Lista de vehiculos disponibles (opcional)"))
        @Valid
        List<VehicleProjection> vehicles,

        @Schema(description = "Matriz de distancias entre todos los nodos (depositos + clientes)")
        @NotNull
        double[][] distanceMatrix,

        @Schema(description = "Tipo de solver a utilizar para la resolucion")
        @NotNull
        TypeSolver solverType,

        @Schema(description = "Solver invocation parameters, by name. Those not sent " +
                "take their default value. Each solver publishes the ones it accepts, with their meaning, " +
                "range and default value, at GET /api/v1/fms/solvers/{type}: GREEDY accepts " +
                "none, RANDOM only 'seed', GENETIC fourteen (populationSize, " +
                "maxEvaluations, minGenerations, crossoverProbability, intraDepotMutationProbability, " +
                "interDepotMutationProbability, elitismCount, tournamentSize, localSearchFrequency, " +
                "interDepotFrequency, restartStagnantGenerations, maxRestarts, heuristicSeedRatio and seed), " +
                "ANNEALING twelve (timeLimitMs, maxLevels, calibrationQuantile, initialAcceptanceRate, " +
                "finalAcceptanceRate, coolingRate, movesPerTemperatureFactor, interDepotMoveProbability, " +
                "depotCandidateRatio, localSearchFrequency, rebalanceFrequency and seed), " +
                "QISKIT four (maxQubits, quantumTimeoutSeconds, classicalTimeLimit and includeMtz) " +
                "and DWAVE one (classicalTimeLimit). " +
                "'seed' fixes the random generator and makes the run reproducible; if not sent, " +
                "the engine draws one and returns it in the response's 'seed' field. " +
                "An undeclared parameter is ignored with a warning; one out of range rejects the request",
                example = "{\"populationSize\": 200, \"maxEvaluations\": 120000, \"seed\": 1234}")
        Map<String, Object> parameters
) {
}
