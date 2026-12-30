"""Avisos que el análisis v2 añade para la validación del gateway (DI-20)."""

from api.validation import quantum_viability_warnings


def test_non_viable_analysis_warns_about_the_classical_fallback():
    warnings = quantum_viability_warnings({"is_viable": False, "features": {}})

    assert [warning["code"] for warning in warnings] == ["QUANTUM_NOT_VIABLE"]
    assert "fallback" in warnings[0]["message"].lower()


def test_viable_or_unknown_analysis_has_no_warnings():
    assert quantum_viability_warnings({"is_viable": True}) == []
    assert quantum_viability_warnings({}) == []
