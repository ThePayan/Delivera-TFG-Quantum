package com.delivera.fms.routing.service;

import com.delivera.fms.routing.config.EngineProperties;
import com.delivera.fms.routing.config.SolverNotFoundException;
import com.delivera.fms.routing.dto.SolverInfo;
import com.delivera.fms.routing.dto.SolverParameter;
import com.delivera.fms.routing.dto.SolverStatus;
import com.delivera.fms.routing.dto.TypeSolver;
import com.delivera.fms.routing.dto.ValidationIssue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Registro central de solvers. Construye un cliente HTTP por cada motor
 * declarado en {@link EngineProperties} y expone tanto los metadatos (para el
 * catalogo publico) como los clientes (para el despacho de problemas).
 *
 * Al derivarse todo de la configuracion, registrar un motor nuevo no requiere
 * tocar esta clase ni ninguna otra: basta con anadir la constante al enum
 * {@link TypeSolver} y su bloque bajo fms.engines en application.yml.
 */
@Service
public class SolverRegistry {

    private static final Logger log = LoggerFactory.getLogger(SolverRegistry.class);

    /** Margen para la sonda de salud: no debe penalizar la respuesta del catalogo. */
    private static final Duration HEALTH_TIMEOUT = Duration.ofSeconds(2);

    private final Map<TypeSolver, RegisteredSolver> solvers;
    private final HealthStatusCache healthCache;

    /**
     * Sondas en curso por URL de motor. Mientras una sonda no termina, quien pida el
     * estado de ese motor (otra peticion al catalogo u otro solver del mismo motor)
     * espera a esa misma sonda en vez de lanzar otra.
     */
    private final Map<String, Mono<SolverStatus>> probesInFlight = new ConcurrentHashMap<>();

    public SolverRegistry(EngineProperties properties, WebClient.Builder builder, HealthStatusCache healthCache) {
        this.healthCache = healthCache;
        Map<TypeSolver, RegisteredSolver> registered = properties.getEngines().entrySet().stream()
                .filter(entry -> entry.getValue().isEnabled())
                .sorted(Comparator
                        .<Map.Entry<TypeSolver, EngineProperties.Engine>>comparingInt(e -> e.getValue().getOrder())
                        .thenComparing(e -> e.getKey().name()))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> build(entry.getKey(), entry.getValue(), builder),
                        (a, b) -> a,
                        LinkedHashMap::new));

        this.solvers = Collections.unmodifiableMap(registered);
        log.info("Registered {} solver(s): {}", solvers.size(), solvers.keySet());
    }

    private RegisteredSolver build(TypeSolver type, EngineProperties.Engine engine, WebClient.Builder builder) {
        SolverInfo info = new SolverInfo(
                type,
                engine.getDisplayName() != null ? engine.getDisplayName() : type.name(),
                engine.getDescription(),
                engine.getStrategy(),
                engine.getTechnology(),
                engine.getVersion(),
                engine.isDeterministic(),
                parameters(type, engine),
                SolverStatus.UNKNOWN);
        return new RegisteredSolver(info, engine.getUrl(), engine.getPath(), engine.getHealthPath(),
                blankToNull(engine.getAnalyzePath()), builder.baseUrl(engine.getUrl()).build());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * Convierte los parametros declarados en configuracion al contrato publico.
     *
     * El valor por defecto se comprueba aqui, una sola vez: un defecto que no
     * case con su tipo es un error del descriptor y aborta el arranque, en lugar
     * de aparecer como fallo al resolver el primer problema.
     */
    private List<SolverParameter> parameters(TypeSolver type, EngineProperties.Engine engine) {
        return engine.getParameters().stream()
                .map(parameter -> new SolverParameter(
                        parameter.getName(),
                        parameter.getDescription(),
                        parameter.getType(),
                        defaultValue(type, parameter),
                        parameter.getMin(),
                        parameter.getMax(),
                        parameter.isRequired(),
                        parameter.getValues()
                    )
                ).toList();
    }

    private Object defaultValue(TypeSolver type, EngineProperties.Parameter parameter) {
        try {
            return parameter.getType().validate(parameter.getDefaultValue());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Invalid default value for parameter '" + parameter.getName()
                    + "' of solver " + type + ": " + ex.getMessage(), ex);
        }
    }

    /**
     * Devuelve el catalogo completo de solvers registrados.
     *
     * @param includeStatus si es true, rellena el campo status con la salud de
     *                      cada motor. El estado sale de la cache si sigue
     *                      vigente; solo se sondean los motores sin entrada
     *                      valida. En caso contrario todos los solvers se
     *                      devuelven como UNKNOWN.
     */
    public List<SolverInfo> findAll(boolean includeStatus) {
        List<SolverInfo> catalog = solvers.values().stream()
                .map(RegisteredSolver::info)
                .toList();
        return includeStatus ? withStatuses(catalog) : catalog;
    }

    /**
     * Devuelve un solver concreto.
     *
     * @throws SolverNotFoundException si el tipo no esta registrado
     */
    public SolverInfo findByType(TypeSolver type, boolean includeStatus) {
        RegisteredSolver solver = solvers.get(type);
        if (solver == null) {
            throw new SolverNotFoundException("Solver not registered: " + type + ". Available: " + solvers.keySet());
        }
        return includeStatus ? solver.info().withStatus(probe(solver)) : solver.info();
    }

    /**
     * Cliente HTTP del motor que implementa el solver indicado.
     *
     * @throws SolverNotFoundException si el tipo no esta registrado
     */
    public WebClient clientFor(TypeSolver type) {
        return registered(type).client();
    }

    /** Ruta del motor que resuelve los problemas de este solver. */
    public String pathFor(TypeSolver type) {
        return registered(type).path();
    }

    /** Ruta de analisis previo del solver, si su motor la ofrece. */
    public Optional<String> analyzePathFor(TypeSolver type) {
        return Optional.ofNullable(registered(type).analyzePath());
    }

    private RegisteredSolver registered(TypeSolver type) {
        RegisteredSolver solver = solvers.get(type);
        if (solver == null) {
            throw new SolverNotFoundException("No engine configured for solver type: " + type
                    + ". Available: " + solvers.keySet());
        }
        return solver;
    }


    /**
     * Completa los parametros recibidos con los valores por defecto declarados en
     * los metadatos y comprueba tipo y rango.
     *
     * Es lo que hace que el valor por defecto sea parte del contrato y no un
     * comentario: el motor recibe siempre la configuracion completa, y el mapa
     * devuelto describe exactamente la ejecucion que se lanza.
     *
     * @throws IllegalArgumentException con el primer error de {@link #checkParameters}
     * @throws SolverNotFoundException  si el tipo no esta registrado
     */
    public Map<String, Object> resolveParameters(TypeSolver type, Map<String, Object> requested) {
        ParameterCheck check = checkParameters(type, requested);
        if (!check.errors().isEmpty()) {
            throw new IllegalArgumentException(check.errors().get(0).message());
        }
        return check.effective();
    }

    /**
     * Comprueba los parametros recibidos contra los metadatos del solver y devuelve
     * todos los problemas a la vez, sin lanzar por ellos. Un parametro no declarado
     * es un aviso; uno obligatorio ausente, no convertible o fuera de rango es un
     * error y no entra en el mapa efectivo.
     *
     * @throws SolverNotFoundException si el tipo no esta registrado
     */
    public ParameterCheck checkParameters(TypeSolver type, Map<String, Object> requested) {
        SolverInfo info = findByType(type, false);
        Map<String, Object> supplied = (requested != null) ? requested : Map.of();
        List<ValidationIssue> errors = new ArrayList<>();
        List<ValidationIssue> warnings = new ArrayList<>();

        Set<String> declared = info.parameters().stream()
                .map(SolverParameter::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String name : supplied.keySet()) {
            if (!declared.contains(name)) {
                log.warn("Solver {} does not declare parameter '{}'; ignored. Declared: {}",
                        type, name, declared);
                warnings.add(new ValidationIssue(ValidationIssue.PARAMETER_UNKNOWN,
                        "Solver " + type + " does not declare parameter '" + name + "'; it will be ignored"));
            }
        }

        Map<String, Object> effective = new LinkedHashMap<>();
        for (SolverParameter parameter : info.parameters()) {
            Object raw = supplied.get(parameter.name());

            if (raw == null) {
                if (parameter.hasDefault()) {
                    effective.put(parameter.name(), parameter.defaultValue());
                } else if (parameter.required()) {
                    errors.add(new ValidationIssue(ValidationIssue.PARAMETER_REQUIRED, "Parameter '"
                            + parameter.name() + "' is required by solver " + type + " and has no default value"));
                }
                continue;
            }

            ValidationIssue problem = problemWith(type, parameter, raw);
            if (problem != null) {
                errors.add(problem);
            } else {
                effective.put(parameter.name(), parameter.type().validate(raw));
            }
        }

        return new ParameterCheck(effective, List.copyOf(errors), List.copyOf(warnings));
    }

    /** Devuelve el problema del valor con el tipo, el rango o la lista declarados, o null si es valido. */
    private ValidationIssue problemWith(TypeSolver type, SolverParameter parameter, Object raw) {
        Object value;
        try {
            value = parameter.type().validate(raw);
        } catch (IllegalArgumentException ex) {
            return new ValidationIssue(ValidationIssue.PARAMETER_INVALID, "Parameter '" + parameter.name()
                    + "' of solver " + type + ": " + ex.getMessage());
        }

        if (value instanceof Number number) {
            double numeric = number.doubleValue();
            if (parameter.min() != null && numeric < parameter.min()) {
                return outOfRange(type, parameter, value, "minimum is " + parameter.min());
            }
            if (parameter.max() != null && numeric > parameter.max()) {
                return outOfRange(type, parameter, value, "maximum is " + parameter.max());
            }
        }

        // Sin esto un valor fuera de la lista pasaba la validacion y lo rechazaba el motor.
        List<String> accepted = parameter.values();
        if (accepted != null && !accepted.isEmpty() && !accepted.contains(String.valueOf(value))) {
            return new ValidationIssue(ValidationIssue.PARAMETER_INVALID, "Parameter '" + parameter.name()
                    + "' of solver " + type + " is '" + value + "' but accepted values are "
                    + String.join(", ", accepted));
        }

        return null;
    }

    private ValidationIssue outOfRange(TypeSolver type, SolverParameter parameter, Object value, String detail) {
        return new ValidationIssue(ValidationIssue.PARAMETER_OUT_OF_RANGE, "Parameter '" + parameter.name()
                + "' of solver " + type + " is " + value + " but " + detail);
    }

    /** Comprueba la salud de todos los motores en paralelo. */
    private List<SolverInfo> withStatuses(List<SolverInfo> catalog) {
        Map<TypeSolver, SolverStatus> statuses = Flux.fromIterable(solvers.values())
                .flatMap(solver -> probeAsync(solver)
                        .map(status -> Map.entry(solver.info().type(), status)))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue)
                .block();

        Map<TypeSolver, SolverStatus> resolved = statuses != null ? statuses : Map.of();
        return catalog.stream()
                .map(info -> info.withStatus(resolved.getOrDefault(info.type(), SolverStatus.DOWN)))
                .toList();
    }

    private SolverStatus probe(RegisteredSolver solver) {
        SolverStatus status = probeAsync(solver).block();
        return status != null ? status : SolverStatus.DOWN;
    }

    private Mono<SolverStatus> probeAsync(RegisteredSolver solver) {
        String url = solver.healthUrl();
        SolverStatus cached = healthCache.get(url).orElse(null);
        if (cached != null) {
            return Mono.just(cached);
        }
        return probesInFlight.computeIfAbsent(url, key -> sendProbe(solver));
    }

    private Mono<SolverStatus> sendProbe(RegisteredSolver solver) {
        String url = solver.healthUrl();
        return solver.client().get()
                .uri(solver.healthPath())
                .retrieve()
                .bodyToMono(String.class)
                .timeout(HEALTH_TIMEOUT)
                .map(body -> SolverStatus.UP)
                .defaultIfEmpty(SolverStatus.UP)
                .onErrorResume(ex -> {
                    log.debug("Health probe failed for {}: {}", url, ex.getMessage());
                    return Mono.just(SolverStatus.DOWN);
                })
                .doOnNext(status -> healthCache.put(url, status))
                // Al terminar sale de las sondas en curso: desde ahi responde la cache.
                .doFinally(signal -> probesInFlight.remove(url))
                .cache();
    }

    /** El motor acaba de resolver un problema, asi que esta vivo. */
    public void markHealthy(TypeSolver type) {
        RegisteredSolver solver = solvers.get(type);
        if (solver != null) {
            healthCache.put(solver.healthUrl(), SolverStatus.UP);
        }
    }

    /**
     * No se pudo hablar con el motor. Se descarta su estado cacheado para que la
     * proxima consulta lo sondee, en vez de marcarlo DOWN: el fallo puede ser de esa
     * peticion (por ejemplo, una resolucion que supera el timeout) y no del motor.
     */
    public void forgetHealth(TypeSolver type) {
        RegisteredSolver solver = solvers.get(type);
        if (solver != null) {
            healthCache.invalidate(solver.healthUrl());
        }
    }

    /** Metadatos publicos de un solver junto a la URL, las rutas y el cliente HTTP de su motor. */
    private record RegisteredSolver(SolverInfo info, String url, String path, String healthPath,
                                    String analyzePath, WebClient client) {

        // La salud es la del servicio: solvers del mismo motor comparten sonda y entrada.
        String healthUrl() {
            return url + healthPath;
        }
    }
}
