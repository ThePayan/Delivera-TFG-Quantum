"""Endpoints que usa Delivera: nombre del solver, coste de más y peticiones simultáneas."""

import asyncio
import json
import threading
import unittest
from unittest.mock import patch

from api.adapter.fallback_adapter import PyvrpFallbackAdapter
from api.main import app
from domain.models import CustomerDto, DepotDto, RouteDto, RoutingRequest, RoutingResponse, VehicleDto

VIABLE = {"is_viable": True}


def make_payload():
    request = RoutingRequest(
        instance_name="delivera", depots=[DepotDto(id="D", x=0, y=0)],
        customers=[CustomerDto(id="C1", x=1, y=0, demand=1), CustomerDto(id="C2", x=2, y=0, demand=1)],
        vehicles=[VehicleDto(id="V", capacity=10)],
    )
    payload = PyvrpFallbackAdapter.to_request(request).model_dump(mode="json", by_alias=True)
    payload["parameters"] = {}
    return payload


def make_response(**changes):
    return RoutingResponse(**{
        "instance_name": "delivera", "solver_used": "IBM Quantum / BSC Simulator",
        "execution_time_ms": 1, "total_distance": 4, "is_feasible": True,
        "routes": [RouteDto(vehicle_id="V", stops=["D", "C1", "C2", "D"], distance=4, load=2)],
        **changes,
    })


async def call(method, path, payload=None):
    messages = []

    async def receive():
        return {"type": "http.request", "body": json.dumps(payload).encode() if payload else b"",
                "more_body": False}

    async def send(message):
        messages.append(message)

    await app({
        "type": "http", "method": method, "path": path, "query_string": b"",
        "headers": [(b"content-type", b"application/json")], "http_version": "1.1",
        "scheme": "http", "server": ("test", 80), "client": ("test", 1234),
    }, receive, send)
    return messages[0]["status"], json.loads(b"".join(m.get("body", b"") for m in messages))


class TestDeliveraEndpoints(unittest.TestCase):
    def test_quantum_solution_names_the_solver_as_delivera_does(self):
        for solver in ["QISKIT", "DWAVE"]:
            with self.subTest(solver=solver), patch(
                "api.main.evaluate_initial_quantum_viability", return_value=VIABLE), patch(
                "api.main.solve_best_quantum_candidate", return_value=(make_response(), {})), patch(
                "services.evaluation_service.solve_with_pyvrp", return_value=make_response()):
                status, payload = asyncio.run(call("POST", f"/api/v2/{solver}/solve", make_payload()))
                self.assertEqual(status, 200)
                self.assertEqual(payload["solverUsed"], solver)

    def test_fallback_keeps_the_name_of_the_classical_solver(self):
        fallback = make_response(solver_used="HGS", fallback_reason="no viable")
        with patch("api.main.evaluate_initial_quantum_viability", return_value={"is_viable": False}), patch(
                "api.main.solve_with_classical_fallback", return_value=fallback):
            _, payload = asyncio.run(call("POST", "/api/v2/QISKIT/solve", make_payload()))
        self.assertEqual(payload["solverUsed"], "HGS")

    def test_quantum_solution_does_not_run_pyvrp_for_metrics_nobody_reads(self):
        with patch("api.main.evaluate_initial_quantum_viability", return_value=VIABLE), patch(
                "api.main.solve_best_quantum_candidate", return_value=(make_response(), {})), patch(
                "services.evaluation_service.solve_with_pyvrp", return_value=make_response()) as reference:
            asyncio.run(call("POST", "/api/v2/QISKIT/solve", make_payload()))
        reference.assert_not_called()

    def test_health_and_analysis_answer_while_a_problem_is_being_solved(self):
        for path, solver in [("/api/v1/HGS-ADC/solve", "api.main.solve_hgs_adc"),
                             ("/api/v2/QISKIT/solve", "api.main.solve_best_quantum_candidate"),
                             ("/api/v2/DWAVE/solve", "api.main.solve_best_quantum_candidate")]:
            with self.subTest(path=path):
                started, release = threading.Event(), threading.Event()
                released = []

                def slow_solver(*_args, **_kwargs):
                    started.set()
                    # Si el engine se bloquea nadie llega a soltarlo y vence el plazo.
                    released.append(release.wait(timeout=2))
                    raise ValueError("fin de la prueba")

                async def scenario():
                    solving = asyncio.create_task(call("POST", path, make_payload()))
                    while not started.is_set():
                        await asyncio.sleep(0.01)
                    health = await call("GET", "/health")
                    analysis = await call("POST", "/api/v2/quantum-routing/analyze", make_payload())
                    release.set()
                    await asyncio.gather(solving, return_exceptions=True)
                    return health[0], analysis[0]

                with patch(solver, side_effect=slow_solver), patch(
                        "api.main.evaluate_initial_quantum_viability", return_value={
                            "is_viable": True, "features": {}, "reason": ""}), patch(
                        "api.main.quantum_viability_warnings", return_value=[]):
                    self.assertEqual(asyncio.run(scenario()), (200, 200))
                self.assertEqual(released, [True])

    def solve_limited(self, limit, is_viable=True):
        """El candidato cuántico hace una ruta de distancia 4 con dos clientes."""
        payload = make_payload()
        payload["depots"][0]["maxDuration"] = limit
        for customer in payload["customers"]:
            customer["serviceDuration"] = 1
        payload["vehicles"].append({**payload["vehicles"][0], "id": "V2"})
        payload["parameters"] = {"classicalTimeLimit": 1}
        with patch("api.main.evaluate_initial_quantum_viability", return_value={"is_viable": is_viable}), patch(
                "services.evaluation_service.prepare_quantum_subrequests",
                side_effect=lambda request, k_offset: ([request], {})), patch(
                "solvers.quantum_qiskit.solve_with_qiskit_with_timeout", return_value=make_response()), patch(
                "services.evaluation_service.expand_quantum_routes", return_value=(make_response(), {})):
            return asyncio.run(call("POST", "/api/v2/QISKIT/solve", payload))[1]

    def test_quantum_route_within_max_duration_is_kept(self):
        self.assertEqual(self.solve_limited(limit=6)["solverUsed"], "QISKIT")

    def test_quantum_route_over_max_duration_goes_to_a_fallback_that_respects_it(self):
        for is_viable in [True, False]:
            with self.subTest(is_viable=is_viable):
                payload = self.solve_limited(limit=5, is_viable=is_viable)
                self.assertEqual(payload["solverUsed"], "HGS")
                self.assertEqual(sorted(route["totalDistance"] for route in payload["routes"]), [2, 4])


if __name__ == "__main__":
    unittest.main()
