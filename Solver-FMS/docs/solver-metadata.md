# Solver metadata

Every solver registered in the gateway carries **mandatory metadata** describing it: what it does
and which parameters it is invoked with. It is what lets the system work as an umbrella over solvers
of different technologies and paradigms, and what makes their results comparable.

## Why

Pitting two algorithms against each other requires knowing that both solve the same problem with
the same configuration. If the parameters live inside each engine's code, as constants, a benchmark
result cannot be reproduced or cited: you have to recompile to change a population size, and nobody
knows with which settings the number in the table was obtained.

The metadata solves that by publishing each solver's parameters with their default values, which
the gateway **actually applies** before invoking the engine. An experiment is described by the
parameter map that was sent plus the solver's `version`.

## Descriptor structure

`GET /api/v1/fms/solvers/{type}` returns the full descriptor. It has two parts.

### 1. Identity and description

| Field | Meaning |
|---|---|
| `type` | Identifier. The same value sent in `solverType` when solving |
| `name` | Human-readable name |
| `description` | **Mandatory.** What the algorithm does, in one sentence |
| `strategy` | Algorithmic family: baseline, constructive heuristic, metaheuristic, exact… |
| `technology` | What it is implemented with. Informative: the gateway depends only on the HTTP contract |
| `version` | Solver version. Pinning it is what makes a benchmark result citable |
| `deterministic` | Whether two runs on the same input give the same solution |
| `status` | Engine health, only when requested with `includeStatus=true`. Results are cached: `UP` for `fms.health-cache.positive-ttl` (30s by default) and `DOWN` for `negative-ttl` (5s) |

### 2. Parameters

`parameters` declares each invocation parameter with its **default value**, which is the one the
gateway applies when the client does not send it:

```json
{
  "name": "populationSize",
  "description": "Individuos por generacion. Mas poblacion explora mas soluciones distintas a costa de mas tiempo por generacion",
  "type": "INTEGER",
  "defaultValue": 150,
  "min": 10.0,
  "max": 2000.0,
  "required": false
}
```

`type` is `INTEGER`, `DECIMAL`, `BOOLEAN` or `ENUM`. For numbers it says whether the parameter admits
decimals: that is what `min`/`max` cannot express, because `elitismCount` (0–100) and
`crossoverProbability` (0–1) look the same in the descriptor and are not. `BOOLEAN` is for
switches without a range, such as `includeMtz` in `QISKIT`; it only accepts JSON `true`
or `false`, not `1` or `"true"`. `ENUM` is for a closed list of texts, declared in `values`, such as
`vehicleStrategy` in `HGS`; any other text is rejected. A parameter without `defaultValue` and with
`required: true` forces the client to send it; without `defaultValue` and without `required`, the
solver decides internally.

The client sends the ones it wants to change in the request's `parameters` map; the rest are filled
in automatically before dispatching to the engine, so that a run always starts from a complete and
known configuration.

What each engine accepts today: `GREEDY` none, `RANDOM` only `seed`, `GENETIC` fourteen,
documented one by one in [engines/genetic-engine.md](engines/genetic-engine.md#parameters),
`ANNEALING` twelve, in [engines/annealing-engine.md](engines/annealing-engine.md#parameters),
`QISKIT` four, `DWAVE` one and `HGS` five, all in [engines/quantum-engine.md](engines/quantum-engine.md#parameters).

## Parameter resolution

It happens in `EngineDispatcher`, before sending the problem to the engine:

1. Parameters the request does not carry are filled with their `defaultValue`.
2. One not declared by the solver is discarded with a log warning.
3. One whose value does not match its type (not a number, decimals while being `INTEGER`, not
   `true`/`false` while being `BOOLEAN`), that falls outside `min`/`max`, or that is not one of
   the declared `values`, is rejected. A `12.7` on `populationSize` is rejected instead of truncated to 12: the engine
   must not run a configuration nobody asked for.
4. A `required` one with neither default nor sent value is rejected.

A rejection answers **422** with the validation report (see
[Validation before solving](#validation-before-solving)), both on `POST /api/v1/fms/routing/solve`
and when solving a stored instance with `POST /api/v1/fms/instances/send`.

An optional parameter without a default is left out of the resolved map. This applies to
`QISKIT.quantumTimeoutSeconds`: omission lets the engine choose its adaptive budget. Sending an
explicit value overrides it. The contract adapter must preserve that omission, and so does the
frontend: it shows those parameters as automatic and does not send them until the user sets a value.

The engine therefore always receives the complete configuration. It lives in the dispatcher and not
in the controller because it is an invariant: any entry path (direct request or instance load)
reaches the engine with the same contract.

## Validation before solving

`POST /api/v1/fms/routing/validate` answers "can this solver solve this problem with these
parameters?" without solving it (DI-20). It takes the same body as `/solve` and answers **200**
whatever the verdict, **400** when the request is malformed (inconsistent matrix or indices) and
**404** when the solver is not registered or is switched off.

```json
{
  "solverType": "GENETIC",
  "solvable": false,
  "errors":   [{ "code": "PARAMETER_OUT_OF_RANGE", "message": "Parameter 'populationSize' of solver GENETIC is 5 but minimum is 10" }],
  "warnings": [{ "code": "PARAMETER_UNKNOWN", "message": "Solver GENETIC does not declare parameter 'foo'; it will be ignored" }],
  "engine": null
}
```

`solvable` is true when there are no errors. The gateway runs these checks for every solver:

| Code | Level | Rule |
|------|-------|------|
| `PARAMETER_UNKNOWN` | warning | A parameter the solver does not declare; it is ignored |
| `PARAMETER_REQUIRED` | error | A required parameter with neither value nor default |
| `PARAMETER_INVALID` | error | A value that does not convert to the declared type, or that is not one of the declared `values` |
| `PARAMETER_OUT_OF_RANGE` | error | A numeric value outside `min`/`max` |
| `CUSTOMER_DEMAND_EXCEEDS_CAPACITY` | error | A customer demands more than the largest vehicle carries; no engine splits deliveries |
| `FLEET_CAPACITY_EXCEEDED` | warning | Total demand above the sum of vehicle capacities. Only a warning because random and greedy repeat trips per vehicle |

Both capacity checks only run when vehicles are sent and every depot has at least one of them: the
engines treat a depot without vehicles as having unlimited capacity and fleet.

`/validate` also probes the engine's health (the same probe and cache as the catalog with
`includeStatus=true`). If the engine is down, the report gets an `ENGINE_UNAVAILABLE` error and the
engine is not asked for its analysis. A healthy state is cached for 30 seconds, so an engine that
has just stopped can still pass for up to that long.

When the solver declares an `analyze-path`, `/validate` also asks the engine and returns its answer
untouched in `engine`. If that answer carries `errors` or `warnings` arrays of `{code, message}`, they
are merged into the report; entries without both fields are ignored. This is how an engine adds its
own checks without the gateway knowing its internals: the quantum engine reports
`QUANTUM_NOT_VIABLE` this way. If the engine answers with a 4xx status it was reached and refused
the problem, so `/solve` would fail too: the report gets an `ENGINE_REJECTED_REQUEST` error. If it
cannot be reached, times out or answers 5xx, the report gets an `ENGINE_ANALYSIS_UNAVAILABLE`
warning. Either way `/validate` answers 200, and the messages carry only the HTTP status, never the
engine's internal URL.

`/solve` and `/instances/send` run the gateway checks before dispatching. With errors they answer **422** with the
same report and do not call the engine; warnings are only logged. They neither probe the engine's
health (a down engine makes the solve itself fail) nor ask for its analysis: the quantum engine already applies its filter while solving, and its verdict is only a
warning.

The data-service relays that report unchanged: its `/fms/routing/solve/cluster` and
`/fms/routing/solve/benchmarks/{name}/cluster` answer **422** with the same body, and the routes view
lists the error messages for each rejected solver. A 422 without a report (an engine's own refusal)
and any other 4xx keep their status with a generic body.

The data-service also exposes the check on its own: `/fms/routing/validate/cluster` and
`/fms/routing/validate/benchmarks/{name}/cluster` take the same body as the solve endpoints and answer
200 with the report, `engine` included. The routes view uses it in its "Check" button: before
running, every slot is checked with every solver marked for it and the parameters set for that
solver, and the "Check" panel shows a matrix of slots by solvers with the reasons. For the quantum
solvers the panel also shows the viability filter indicators taken from `engine`; this replaces the
former per-group quantum viability panel.

## Health cache

`includeStatus=true` probes each engine's `/actuator/health` and caches the result in the gateway.
There are two TTLs, configured under `fms.health-cache`:

- **Positive (`positive-ttl`, 30s):** an engine that answered correctly is not probed again during
  that window. Healthy engines rarely change state, so this removes most of the latency.
- **Negative (`negative-ttl`, 5s):** a failed probe is cached for less time, so an engine that comes
  back is detected quickly and the catalogue stops reporting it as `DOWN`.

Entries are keyed by the engine's URL and created on demand, so an engine added to `fms.engines` is
cached automatically the first time its status is requested; there is no per-solver registration.
Keying by URL means that solvers sharing an engine, like `QISKIT` and `DWAVE`, share one probe and
one entry.

- **Only expired entries are probed.** A catalogue request costs at most one health check per
  engine without a valid entry.
- **No duplicate probes.** While a probe is running, any other request for that engine (another
  catalogue call, or another solver of the same engine) waits for it instead of starting its own.
- **Solving updates the cache.** A successful solve marks the engine `UP`. A failure to reach the
  engine discards its entry, so the next request probes it again; it is not marked `DOWN`, because
  the failure may belong to that request (a solve that exceeds the timeout) and not to the engine.
  An error response from the engine leaves the entry as it is: the engine answered.

## Registering a solver

The metadata lives in the gateway's configuration, not inside the engine. That is the decision that
makes the system an umbrella: a solver written in Python, a commercial one or an exact one integrate
the same way, without implementing any Java contract, only by exposing two HTTP endpoints
(`POST /api/v1/engine/solve` and `GET /actuator/health`).

1. Add the constant to the `TypeSolver` enum.
2. Add its block under `fms.engines` in `application.yml`, with its description and parameters.

```yaml
fms:
  engines:
    ortools:
      url: http://ortools-engine:8094
      display-name: OR-Tools CP-SAT
      description: Exact solver with a time limit on CP-SAT
      strategy: Exact
      technology: Python 3.12 / OR-Tools
      version: 1.0.0
      deterministic: true
      order: 40
      parameters:
        - name: timeLimitSeconds
          description: Solver time budget
          type: INTEGER
          default-value: 60
          min: 1
          max: 3600
```

No Java class changes: the HTTP client, the dispatch, the catalogue and the parameter resolution are
derived from that block. `enabled: false` removes an engine from the catalogue without deleting its
configuration.

An engine with other paths declares them in the same block:

| Key | Default | Meaning |
| --- | --- | --- |
| `path` | `/api/v1/engine/solve` | Where the gateway sends the problem to solve |
| `health-path` | `/actuator/health` | What the health probe calls |
| `analyze-path` | not set | Analysis without solving, behind `POST /api/v1/fms/routing/analyze`, and merged into `POST /api/v1/fms/routing/validate`. Without it, `/analyze` answers 400 for the solver |

The Python engine of the quantum line uses all three: `/health` for its health, and its own paths
for solving (`HGS`) and analysing (`QISKIT` and `DWAVE`).

An engine may ignore the `parameters` map it receives entirely (that is what the greedy one does). If
it wants to use it, the only rule is that **its defaults match the declared ones**: otherwise the
descriptor would be describing a run that is not the one that happens.

## Use in experimentation and benchmarking

What the parameters give you is the ability to launch the same instance with different
configurations of the same algorithm without recompiling anything:

```bash
curl -X POST "http://localhost:8090/api/v1/fms/instances/send?fileName=p01&solverType=GENETIC" \
  -H "Content-Type: application/json" \
  -d '{"populationSize": 300, "maxEvaluations": 150000}'
```

With one important caveat: **the genetic and random engines are not reproducible**. Two runs with
the same parameters on the same instance give different results, because their random generator
starts from a seed that can be neither fixed nor queried. When comparing two configurations, a small
cost difference may be chance and not improvement: repeat each several times and compare means, not
single runs.

What the descriptor does **not** say is which problem constraints each engine honours: that the
greedy one ignores the maximum route duration and the number of vehicles, or that the genetic one
does take them into account. That information exists, but in prose: it is in the comparison table of
the [README](README.md) and in each engine's sheet. Keep it in mind when comparing results, because
an engine that ignores a constraint may win on distance precisely because of that.

## Decisions and known limits

- **The metadata is declared by the integrator, not the engine.** An engine could expose it itself
  and the gateway discover it at start-up. Configuration was preferred because it imposes nothing on
  the integrated solver, which is exactly what allows absorbing foreign technologies. The cost is
  that the descriptor and the real behaviour can drift apart: they are two artifacts that must be
  maintained together.
- **The descriptor only covers identity and parameters.** It does not declare objective functions or
  supported problem features. A `constraints` block with that vocabulary was tried and removed:
  nothing consumed it, it duplicated what each engine's documentation already says, and it forced
  maintaining a catalogue of hypothetical features. If some day a program must decide whether a
  solver fits an instance, that is the moment to reintroduce it.
