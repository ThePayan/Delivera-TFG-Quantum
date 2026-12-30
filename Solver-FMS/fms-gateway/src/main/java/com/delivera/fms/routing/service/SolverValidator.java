package com.delivera.fms.routing.service;

import com.delivera.fms.routing.config.EngineUnavailableException;
import com.delivera.fms.routing.config.SolverValidationException;
import com.delivera.fms.routing.dto.CustomerDto;
import com.delivera.fms.routing.dto.RoutingRequest;
import com.delivera.fms.routing.dto.SolverStatus;
import com.delivera.fms.routing.dto.TypeSolver;
import com.delivera.fms.routing.dto.ValidationIssue;
import com.delivera.fms.routing.dto.ValidationReport;
import com.delivera.fms.routing.dto.VehicleDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Responde si un solver puede resolver un problema con unos parametros, sin
 * resolverlo (DI-20). El gateway hace las comprobaciones comunes a todos los
 * solvers: parametros contra los metadatos y capacidad de la flota. Si se pide y
 * el motor declara analisis previo, se anade su veredicto: el gateway copia los
 * arrays "errors" y "warnings" de su respuesta y la guarda entera en "engine".
 * Si el motor esta caido segun su sonda de salud, es un error y no se le pide nada.
 */
@Service
public class SolverValidator {

    private static final Logger log = LoggerFactory.getLogger(SolverValidator.class);

    private final SolverRegistry registry;
    private final EngineDispatcher dispatcher;

    public SolverValidator(SolverRegistry registry, EngineDispatcher dispatcher) {
        this.registry = registry;
        this.dispatcher = dispatcher;
    }

    /**
     * @param includeEngineAnalysis si es true se pregunta al motor: primero su salud, y si
     *                              ofrece analisis previo, su veredicto. {@link #requireSolvable} lo pasa a false
     * @throws com.delivera.fms.routing.config.SolverNotFoundException si el solver no esta registrado
     */
    public ValidationReport validate(RoutingRequest request, boolean includeEngineAnalysis) {
        TypeSolver type = request.solverType();
        ParameterCheck parameters = registry.checkParameters(type, request.parameters());
        List<ValidationIssue> errors = new ArrayList<>(parameters.errors());
        List<ValidationIssue> warnings = new ArrayList<>(parameters.warnings());

        checkCapacity(request, errors, warnings);

        if (includeEngineAnalysis && registry.findByType(type, true).status() == SolverStatus.DOWN) {
            // Un motor caido no resolvera nada; tampoco se le pide el analisis.
            errors.add(new ValidationIssue(ValidationIssue.ENGINE_UNAVAILABLE,
                    "The " + type + " engine is not answering, so it cannot solve the problem now"));
            return ValidationReport.of(type, errors, warnings, null);
        }

        Map<String, Object> engine = null;
        if (includeEngineAnalysis && registry.analyzePathFor(type).isPresent()) {
            try {
                engine = dispatcher.analyze(request);
                errors.addAll(engineIssues(engine.get("errors")));
                warnings.addAll(engineIssues(engine.get("warnings")));
            } catch (WebClientResponseException ex) {
                // Solo el codigo HTTP: el mensaje de WebClient incluye la URL interna del motor.
                log.warn("Analysis of solver {} answered {}: {}", type, ex.getStatusCode(),
                        ex.getResponseBodyAsString());
                if (ex.getStatusCode().is4xxClientError()) {
                    // El motor se alcanzo y rechazo el problema: /solve fallaria igual.
                    errors.add(new ValidationIssue(ValidationIssue.ENGINE_REJECTED_REQUEST,
                            "The " + type + " engine rejected the problem with status " + ex.getStatusCode().value()));
                } else {
                    warnings.add(unavailable(type, "status " + ex.getStatusCode().value()));
                }
            } catch (EngineUnavailableException ex) {
                log.warn("Analysis of solver {} unavailable: {}", type, ex.getMessage());
                warnings.add(unavailable(type, "the engine could not be reached"));
            }
        }

        return ValidationReport.of(type, errors, warnings, engine);
    }

    /**
     * Paso previo a despachar, comun a /solve y a las instancias guardadas: lanza el
     * informe si hay errores y deja los avisos en el log. No pregunta al motor: el unico
     * con analisis previo (el cuantico) ya aplica su filtro al resolver, y su veredicto
     * es solo un aviso.
     *
     * @throws SolverValidationException si el solver no puede resolver el problema
     */
    public void requireSolvable(RoutingRequest request) {
        ValidationReport report = validate(request, false);
        if (!report.solvable()) {
            throw new SolverValidationException(report);
        }
        report.warnings().forEach(warning -> log.info("Problem '{}' for {}: {}",
                request.problemId(), request.solverType(), warning.message()));
    }

    private static ValidationIssue unavailable(TypeSolver type, String reason) {
        return new ValidationIssue(ValidationIssue.ENGINE_ANALYSIS_UNAVAILABLE,
                "The " + type + " engine could not analyse the problem: " + reason);
    }

    /**
     * Ningun motor CVRP parte una entrega, asi que un cliente que pide mas de lo que
     * carga el mayor vehiculo no tiene solucion. Superar la capacidad total de la
     * flota solo es un aviso: random y greedy hacen varios viajes por vehiculo.
     * Sin vehiculos no hay nada que comprobar, y tampoco si algun deposito no tiene
     * ninguno: los motores tratan ese deposito como de capacidad y flota ilimitadas.
     */
    private static void checkCapacity(RoutingRequest request, List<ValidationIssue> errors,
                                      List<ValidationIssue> warnings) {
        List<VehicleDto> vehicles = request.vehicles();
        if (vehicles == null || vehicles.isEmpty()) {
            return;
        }
        Set<String> depotsWithVehicles = vehicles.stream()
                .map(VehicleDto::startDepotId)
                .collect(Collectors.toSet());
        boolean someDepotUnlimited = request.depots().stream()
                .anyMatch(depot -> !depotsWithVehicles.contains(depot.id()));
        if (someDepotUnlimited) {
            return;
        }

        long largest = vehicles.stream().mapToLong(VehicleDto::capacity).max().orElse(0);
        long fleet = vehicles.stream().mapToLong(VehicleDto::capacity).sum();
        long demand = 0;
        for (CustomerDto customer : request.customers()) {
            demand += customer.demand();
            if (customer.demand() > largest) {
                errors.add(new ValidationIssue(ValidationIssue.CUSTOMER_DEMAND_EXCEEDS_CAPACITY,
                        "Customer " + customer.id() + " demands " + customer.demand()
                                + " but the largest vehicle carries " + largest));
            }
        }
        if (demand > fleet) {
            warnings.add(new ValidationIssue(ValidationIssue.FLEET_CAPACITY_EXCEEDED,
                    "Total demand is " + demand + " but the fleet carries " + fleet
                            + " per trip; only solvers that repeat trips can serve it"));
        }
    }

    /** Problemas que declara el motor: solo las entradas con "code" y "message" de texto. */
    private static List<ValidationIssue> engineIssues(Object raw) {
        if (!(raw instanceof List<?> entries)) {
            return List.of();
        }
        List<ValidationIssue> issues = new ArrayList<>();
        for (Object entry : entries) {
            if (entry instanceof Map<?, ?> map
                    && map.get("code") instanceof String code
                    && map.get("message") instanceof String message) {
                issues.add(new ValidationIssue(code, message));
            }
        }
        return issues;
    }
}
