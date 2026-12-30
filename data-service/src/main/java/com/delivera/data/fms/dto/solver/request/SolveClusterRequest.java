package com.delivera.data.fms.dto.solver.request;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter 
@Setter 
public class SolveClusterRequest {

    private  Set<UUID> customers;

    private  Set<UUID> depots;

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
    Map<String, Object> parameters;

}
