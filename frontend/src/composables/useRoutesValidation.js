import { computed, ref, watch } from "vue"
import { useI18n } from "vue-i18n"
import { useServices } from "./useServices"

// Umbrales del filtro inicial del engine cuántico: un problema es apto si pasa los tres.
export const VIABILITY_THRESHOLDS = [
    { key: "demand_granularity", label: "G", limit: "< 0.6", passes: value => value < 0.6 },
    { key: "capacity_tightness", label: "Tc", limit: "≤ 0.9", passes: value => value <= 0.9 },
    { key: "spatial_compressibility_index", label: "S", limit: "≤ 1.2", passes: value => value <= 1.2 },
]

// De peor a mejor: el estado de una ranura es el peor de sus celdas.
const SEVERITY = ["error", "failed", "noDepot", "warning", "ok"]

function indicators(features) {
    return VIABILITY_THRESHOLDS.map(({ key, label, limit, passes }) => {
        const value = typeof features[key] === "number" ? features[key] : null
        // Sin valor no se puede decir que falle: se muestra "-" y no se marca.
        return { key, label, value, limit, failing: value !== null && !passes(value) }
    })
}

function fromReport(report) {
    const errors = report?.errors || []
    const warnings = report?.warnings || []
    const features = report?.engine?.analysis?.features
    return {
        status: errors.length ? "error" : (warnings.length ? "warning" : "ok"),
        errors,
        warnings,
        indicators: features ? indicators(features) : null,
    }
}

function failed(message) {
    return { status: "failed", errors: [{ code: "VALIDATION_FAILED", message }], warnings: [], indicators: null }
}

function worst(statuses) {
    return SEVERITY.find(status => statuses.includes(status)) ?? null
}

/**
 * Comprueba antes de ejecutar si cada solver marcado puede resolver cada ranura con
 * los parámetros configurados (DI-20): /validate del data-service, que reenvía el
 * informe del FMS. Sustituye al análisis de viabilidad cuántica por grupo: en las
 * celdas cuánticas el informe trae el filtro del engine y se muestran sus indicadores.
 */
export function useRoutesValidation(
    { slotRows, solverParams, getSolverNames, getSolverParamsValues },
    { groups },
    { isBenchmark, selectedBenchmark }
) {
    const { t } = useI18n()
    const dataApi = useServices('data-service')

    // { [slotId]: { [solver]: { status, errors, warnings, indicators } } }
    const validationBySlot = ref({})
    const validating = ref(false)

    function validateUrl(solver) {
        const base = isBenchmark()
            ? `/fms/routing/validate/benchmarks/${selectedBenchmark.value}/cluster`
            : "/fms/routing/validate/cluster"
        return `${base}?solverType=${solver}`
    }

    async function validateCell(slotRow, solver) {
        const { customers, depots } = slotRow.instance
        // Sin unidad no hay desde dónde salir: no hay problema que comprobar.
        if (!depots?.size) {
            return { status: "noDepot", errors: [], warnings: [], indicators: null }
        }
        try {
            const response = await dataApi.post(validateUrl(solver), {
                customers: Array.from(customers),
                depots: Array.from(depots),
                parameters: getSolverParamsValues(solver),
            })
            const body = await response.json().catch(() => null)
            if (!response.ok) {
                return failed(body?.message || body?.code || `HTTP ${response.status}`)
            }
            return fromReport(body)
        } catch {
            return failed(t('error.connection'))
        }
    }

    function store(slotId, solver, cell) {
        validationBySlot.value = {
            ...validationBySlot.value,
            [slotId]: { ...validationBySlot.value[slotId], [solver]: cell },
        }
    }

    async function validateSlots() {
        validationBySlot.value = {}
        validating.value = true
        try {
            const checks = []
            for (const slotRow of slotRows.value) {
                for (const solver of getSolverNames().filter(name => slotRow[name])) {
                    checks.push(validateCell(slotRow, solver).then(cell => store(slotRow.id, solver, cell)))
                }
            }
            await Promise.all(checks)
        } finally {
            validating.value = false
        }
    }

    function resetValidation() {
        validationBySlot.value = {}
    }

    // Una comprobación solo vale para lo que se comprobó.
    watch(() => solverParams.value, resetValidation, { deep: true })
    watch(() => groups.value, resetValidation)

    // Una fila por ranura comprobada, en el orden de las ranuras.
    const validationRows = computed(() =>
        slotRows.value
            .filter(slotRow => validationBySlot.value[slotRow.id])
            .map(slotRow => {
                const cells = validationBySlot.value[slotRow.id]
                return {
                    id: slotRow.id,
                    totalCustomers: slotRow.totalCustomers,
                    cells,
                    status: worst(Object.values(cells).map(cell => cell.status)),
                }
            })
    )

    // Columnas: los solvers comprobados en alguna ranura, en el orden del catálogo.
    const validationSolvers = computed(() =>
        getSolverNames().filter(solver =>
            Object.values(validationBySlot.value).some(cells => cells[solver]))
    )

    const validationMessages = computed(() =>
        validationRows.value.flatMap(row =>
            validationSolvers.value
                .filter(solver => row.cells[solver])
                .flatMap(solver => [
                    ...row.cells[solver].errors.map(issue => ({ slotId: row.id, solver, level: "error", ...issue })),
                    ...row.cells[solver].warnings.map(issue => ({ slotId: row.id, solver, level: "warning", ...issue })),
                ]))
    )

    const validationSummary = computed(() => {
        const statuses = Object.values(validationBySlot.value).flatMap(cells => Object.values(cells).map(cell => cell.status))
        const count = status => statuses.filter(value => value === status).length
        return {
            checked: statuses.length,
            ok: count("ok"),
            warning: count("warning"),
            error: count("error"),
            failed: count("failed"),
            noDepot: count("noDepot"),
        }
    })

    return {
        validationBySlot,
        validating,
        validationRows,
        validationSolvers,
        validationMessages,
        validationSummary,
        validateSlots,
        resetValidation,
    }
}
