# quantum-engine

**Port 8095** · Python 3.14 / FastAPI + Qiskit + D-Wave Ocean · code in [`engines/quantum-solver-ms`](../../engines/quantum-solver-ms) · solvers `QISKIT`, `DWAVE` and `HGS`

## What it is for

The hybrid quantum-classical engine of the quantum line. It splits the instance by depot and tries
to solve each region on a quantum backend: QAOA on a local Qiskit simulator (solver `QISKIT`) or
D-Wave's Leap hybrid solver in the cloud (solver `DWAVE`). When the quantum path is not viable it
falls back to PyVRP2. The integration is experimental. With 24 simulated qubits only very small
instances reach the Qiskit part.

## Where the code lives

The solver of the quantum line (`cqvrp`, by Manuel García Gómez) lives inside Solver-FMS, in
[`engines/quantum-solver-ms`](../../engines/quantum-solver-ms), like the other engines. That folder
holds its code, its tests and its [`Dockerfile`](../../engines/quantum-solver-ms/Dockerfile): base
image, dependencies, port and health check. The `quantum-engine` service in
[`docker-compose.yml`](../../docker-compose.yml) builds it from there.

## Endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/health` | Service details and supported backends; used by the Docker health check and the gateway's probe |
| POST | `/api/v1/quantum-routing/analyze` | Initial viability filter on a `cqvrp` request, without solving |
| POST | `/api/v2/quantum-routing/analyze` | The same filter on a Delivera request, translated by the adapter, plus a `warnings` array for the gateway's validation |
| POST | `/api/v1/quantum-routing/solve` | Solves a `cqvrp` request and returns routes and metrics |
| POST | `/api/v2/QISKIT/solve` | Solves a Delivera request on the Qiskit backend, reading the options from `parameters` |
| POST | `/api/v2/DWAVE/solve` | Solves a Delivera request on the D-Wave backend, reading the options from `parameters` |
| POST | `/api/v1/HGS-ADC/solve` | Solves a Delivera request with PyVRP, reading the options from `parameters` |
| POST | `/api/v1/adapter/test`, `/api/v1/manifest/test` | Debugging: the adapter's translation and the service manifest |

Inside, the quantum path still uses the `cqvrp` contract (x/y coordinates, fleet per depot,
options in `X-*` headers). The `/api/v2/*` endpoints wrap it: the adapter in `api/adapter`
translates the Delivera request, passes its `parameters` as those options and translates the
response back.

## In the gateway

`cqvrp` has two quantum backends, and the gateway registers each one as its own solver. Both point
to this same engine, and each solver has its own solve path, which picks the backend:

| Solver | Backend | Where it runs | Qubit limit |
| --- | --- | --- | --- |
| `QISKIT` | QAOA on each region's QUBO | Local Qiskit simulator, inside the engine | Q_max (24 today) |
| `DWAVE` | Constrained quadratic model (CQM) on each region, with MTZ against subtours | D-Wave Leap hybrid solver, in the cloud | None from the simulator; Leap's own limits |

Both appear in `GET /api/v1/fms/solvers` with their metadata and parameters (blocks
`fms.engines.qiskit` and `fms.engines.dwave` in the gateway's `application.yml`), and the gateway
validates those parameters like any other solver's. Each block declares the engine's own paths
(see [solver-metadata.md](../solver-metadata.md)): health on `/health`, solving on
`/api/v2/QISKIT/solve` or `/api/v2/DWAVE/solve`, and analysis on `/api/v2/quantum-routing/analyze`.

- **Analysis.** `POST /api/v1/fms/routing/analyze` with `solverType` `QISKIT` or `DWAVE` forwards
  the problem to `/api/v2/quantum-routing/analyze` and returns the initial viability filter
  untouched. The routes wizard uses it to show the quantum viability of each group.
- **Validation.** `POST /api/v1/fms/routing/validate` with `solverType` `QISKIT` or `DWAVE` also
  calls that analysis. When the filter rejects the problem, the v2 analysis carries a
  `QUANTUM_NOT_VIABLE` entry in its top-level `warnings` array, which the gateway merges into its
  report. It is a warning and never an error: the engine still solves the problem with the
  classical fallback (PyVRP). The filter is the same for both solvers and does not count qubits.
- **Solving.** `POST /api/v1/fms/routing/solve` sends the problem to the solver's `/api/v2/*`
  endpoint. `solverUsed` is `"QISKIT"` or `"DWAVE"` when the quantum route solves the problem and
  `"HGS"` when the classical fallback does. Unlike `/api/v1/quantum-routing/solve`, these
  endpoints do not run PyVRP afterwards to compare costs, because the response has no metrics.

The engine also serves a third solver, `HGS` (block `fms.engines.hgs`): PyVRP's hybrid genetic
search, solved through `/api/v1/HGS-ADC/solve`, which already spoke the Delivera contract. It
declares `classicalTimeLimit` (5 s by default), `seed` and `maxVehicleRepetition`, and answers with
`solverUsed: "HGS"`. data-service also accepts the `"HGS-ADC"` of earlier engine versions.

`FMS_ENGINES_QISKIT_ENABLED=false`, `FMS_ENGINES_DWAVE_ENABLED=false` or
`FMS_ENGINES_HGS_ENABLED=false` in the gateway removes that solver from the catalogue.

## D-Wave credentials

The `DWAVE` backend calls D-Wave Leap, so it needs an API token, network access and quota. The
engine reads it from `DWAVE_API_TOKEN`, which `docker-compose.yml` passes through only when it is
set: export it in the shell or put it in a `.env` file next to `docker-compose.yml` (ignored by
Git). The token never goes into the repository. Without it, `cqvrp` cannot reach Leap, discards
the quantum candidates and solves the instance with PyVRP, giving the reason in the response.

## Parameters

They mirror the `X-*` headers of `cqvrp`, with the same defaults, so each descriptor matches the
run that happens.

`QISKIT`:

| Parameter | Type | Default | Range | `cqvrp` header | Meaning |
| --- | --- | --- | --- | --- | --- |
| `maxQubits` | INTEGER | 24 | 1–24 | `X-Max-Qubits` | Largest QUBO that may go to the simulator (Q_max). A region that needs more is solved with PyVRP |
| `quantumTimeoutSeconds` | DECIMAL | Omitted, adaptive | 1–300 | `X-Quantum-Timeout-Seconds` | Optional wall-clock limit per candidate. An explicit value replaces the adaptive budget |
| `classicalTimeLimit` | INTEGER | 60 | 1–300 | `X-Classical-Time-Limit` | PyVRP budget for the fallback and for the classical reference. PyVRP always uses all of it |
| `includeMtz` | BOOLEAN | false | | `X-Include-Mtz` | Adds MTZ constraints against subtours, at the cost of many more qubits |

`DWAVE`:

| Parameter | Type | Default | Range | `cqvrp` header | Meaning |
| --- | --- | --- | --- | --- | --- |
| `classicalTimeLimit` | INTEGER | 60 | 1–300 | `X-Classical-Time-Limit` | Same as in `QISKIT` |

`HGS`:

| Parameter | Type | Default | Range | Meaning |
| --- | --- | --- | --- | --- |
| `classicalTimeLimit` | DECIMAL | 5.0 | 0.1–300 | Search time in seconds. PyVRP uses all of it |
| `seed` | INTEGER | Omitted, the engine uses 42 | 0–2147483647 | Seed of the search |
| `maxVehicleRepetition` | INTEGER | 1 | 1–10 | Maximum number of trips per vehicle, the first one included |
| `vehicleStrategy` | ENUM | `future_hybrid` | `robin_round`, `distance`, `load`, `hybrid`, `future_hybrid` | How trips are shared out among equivalent vehicles |
| `vehicleStrategyConfig` | ENUM | `interurban` | `urban`, `interurban`, `heavy_goods`, `balanced` | Weights of distance and load in the two hybrid strategies; the others ignore it |

`vehicleStrategy` and `vehicleStrategyConfig` only have an effect when `maxVehicleRepetition` is
above 1: with a single trip per vehicle every route goes to an unused one. `hybrid` and
`future_hybrid` currently give the same assignment.

`maxQubits`, `quantumTimeoutSeconds` and `includeMtz` do not apply to D-Wave: `cqvrp` ignores
them on that path, always includes MTZ in the CQM and does not limit its run time (Leap's default
applies).

The gateway does not insert `quantumTimeoutSeconds` when it is omitted. The future contract adapter
must then omit `X-Quantum-Timeout-Seconds` too. With the default QAOA settings, the engine allows
60 s up to 10 qubits, 90 s up to 14, 150 s up to 18, 210 s up to 21 and 300 s up to 24, including
startup margin. Budgets for several regions accumulate up to 300 s per candidate. The engine
returns as soon as the calculation finishes. See the [engine README](../../engines/quantum-solver-ms/README.md).

The number of extra candidates remains fixed at 3 in the API. QAOA supports a seed from Python,
but the gateway does not expose it yet. Successful quantum routes are expanded to the original
customers with an open PyVRP path, with a default search budget of 0.1 s per multi-customer group.
The classical reference has its own budget, 60 s by default.

The gateway's HTTP timeout for `QISKIT` is 1530 s: four candidates of up to 300 s, a classical
execution of up to 300 s and 30 s of margin. It is a transport timeout, independent of the engine's
per-candidate budget. Preparation and route expansion also consume time. Other solvers retain
the 300 s HTTP timeout.

`quantum_viability.py` uses `count_qiskit_qubits()` from the engine. The counter and the solver
share the model builder and count the final QUBO variables, including auxiliary bits. Counting
does not run QAOA. Fitting in the qubit limit does not guarantee a feasible solution. The local
code used for counting must match the service version used for the HTTP `/analyze` call.

## Configuration

| Variable | Default | Meaning |
| --- | --- | --- |
| `QUANTUM_MAX_QUBITS` | 24 | Declared by Docker, not consumed by the API yet. The API limit remains fixed at 24 |
| `DWAVE_API_TOKEN` | not set | D-Wave Leap token for the `DWAVE` solver |

## Pending changes in the engine

The solving and analysis endpoints run in worker threads, so a long run does not block `/health`
or other requests. The engine already transpiles QAOA circuits to basic gates, reads results by
variable name and rejects infeasible or incomplete routes. Simulation uses `StatevectorSampler` below 18 qubits
and Aer from 18, selecting GPU when Aer offers it, otherwise CPU. The gateway no longer needs
`/api/v1/engine/solve` or `/actuator/health` from this engine: it uses the paths each solver
declares. Remaining integration work:

- `QUANTUM_MAX_QUBITS` as the default and upper bound of the `X-Max-Qubits` header, instead of a
  fixed 24.

## Running it

The service belongs to the `quantum` profile, because its image is heavy (Qiskit, PyVRP and D-Wave
Ocean) and the engine is experimental. Without the profile the rest of Solver-FMS starts as before
and the gateway lists `QISKIT` and `DWAVE` as `DOWN`.

```bash
docker compose --profile quantum up --build
```
