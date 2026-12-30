"""Problemas que el análisis previo comunica al gateway de Delivera (DI-20).

El gateway copia los arrays "errors" y "warnings" de la respuesta de /analyze a su
informe de validación. Este módulo no importa ningún solver, así que se puede
probar sin Qiskit ni PyVRP.
"""

from typing import Any, Dict, List

QUANTUM_NOT_VIABLE = "QUANTUM_NOT_VIABLE"


def quantum_viability_warnings(viability: Dict[str, Any]) -> List[Dict[str, str]]:
    """Avisa cuando el filtro inicial descarta la vía cuántica.

    Es un aviso y no un error: el engine sigue resolviendo con el fallback clásico.
    """
    if viability.get("is_viable") is False:
        return [{
            "code": QUANTUM_NOT_VIABLE,
            "message": "The quantum viability filter rejects this problem; "
                       "it will be solved with the classical fallback (PyVRP)",
        }]
    return []
