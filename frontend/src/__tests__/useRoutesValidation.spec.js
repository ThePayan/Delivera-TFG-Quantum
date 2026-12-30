import { describe, it, expect, vi, beforeEach } from 'vitest'
import { nextTick, ref } from 'vue'

const { apiPost } = vi.hoisted(() => ({ apiPost: vi.fn() }))
vi.mock('@/composables/useServices', () => ({ useServices: () => ({ post: apiPost }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

import { useRoutesValidation } from '@/composables/useRoutesValidation'

const SOLVERS = ['GREEDY', 'GENETIC', 'QISKIT']

const REPORTS = {
  GREEDY: { solverType: 'GREEDY', solvable: true, errors: [], warnings: [], engine: null },
  GENETIC: {
    solverType: 'GENETIC', solvable: false,
    errors: [{ code: 'PARAMETER_OUT_OF_RANGE', message: "Parameter 'populationSize' of solver GENETIC is 5 but minimum is 10" }],
    warnings: [], engine: null,
  },
  QISKIT: {
    solverType: 'QISKIT', solvable: true, errors: [],
    warnings: [{ code: 'QUANTUM_NOT_VIABLE', message: 'it will be solved with the classical fallback (PyVRP)' }],
    engine: { analysis: { is_viable: false, features: { demand_granularity: 0.3, capacity_tightness: 0.95, spatial_compressibility_index: 1.1 } } },
  },
}

function response(status, body) {
  return { ok: status < 400, status, json: async () => body }
}

// El gateway responde según el solver de la URL.
function answerWith(bySolver) {
  apiPost.mockImplementation(async (url) => {
    const solver = new URL(url, 'http://x').searchParams.get('solverType')
    const answer = bySolver[solver]
    if (answer instanceof Error) throw answer
    return answer
  })
}

function setup({ benchmark = false, rows } = {}) {
  const slotRows = ref(rows ?? [
    { id: 0, totalCustomers: 2, instance: { customers: new Set(['C1', 'C2']), depots: new Set(['D1']) }, GREEDY: true, GENETIC: true, QISKIT: false },
    { id: 1, totalCustomers: 1, instance: { customers: new Set(['C3']), depots: new Set(['D2']) }, GREEDY: false, GENETIC: false, QISKIT: true },
  ])
  const solverParams = ref([['GENETIC', [{ name: 'populationSize', value: 5 }]]])
  const groups = ref({ clusters: [] })
  const getSolverParamsValues = (solver) =>
    Object.fromEntries((solverParams.value.find(([name]) => name === solver)?.[1] || []).map((p) => [p.name, p.value]))
  const utils = useRoutesValidation(
    { slotRows, solverParams, getSolverNames: () => SOLVERS, getSolverParamsValues },
    { groups },
    { isBenchmark: () => benchmark, selectedBenchmark: ref('p01') },
  )
  return { ...utils, slotRows, solverParams, groups }
}

describe('useRoutesValidation', () => {
  beforeEach(() => {
    apiPost.mockReset()
  })

  it('comprueba cada ranura con cada solver marcado y sus parámetros', async () => {
    answerWith({ GREEDY: response(200, REPORTS.GREEDY), GENETIC: response(200, REPORTS.GENETIC), QISKIT: response(200, REPORTS.QISKIT) })
    const { validateSlots } = setup()

    await validateSlots()

    expect(apiPost).toHaveBeenCalledTimes(3)
    expect(apiPost).toHaveBeenCalledWith('/fms/routing/validate/cluster?solverType=GENETIC',
      { customers: ['C1', 'C2'], depots: ['D1'], parameters: { populationSize: 5 } })
    expect(apiPost).toHaveBeenCalledWith('/fms/routing/validate/cluster?solverType=QISKIT',
      { customers: ['C3'], depots: ['D2'], parameters: {} })
  })

  it('usa la ruta del benchmark cuando los datos vienen de uno', async () => {
    answerWith({ GREEDY: response(200, REPORTS.GREEDY), GENETIC: response(200, REPORTS.GENETIC), QISKIT: response(200, REPORTS.QISKIT) })

    await setup({ benchmark: true }).validateSlots()

    expect(apiPost.mock.calls[0][0]).toMatch(/^\/fms\/routing\/validate\/benchmarks\/p01\/cluster\?solverType=/)
  })

  it('marca cada celda como apta, con avisos o con errores, y trae los indicadores cuánticos', async () => {
    answerWith({ GREEDY: response(200, REPORTS.GREEDY), GENETIC: response(200, REPORTS.GENETIC), QISKIT: response(200, REPORTS.QISKIT) })
    const { validateSlots, validationRows, validationSolvers } = setup()

    await validateSlots()

    expect(validationSolvers.value).toEqual(SOLVERS)
    const [slot0, slot1] = validationRows.value
    expect(slot0.cells.GREEDY.status).toBe('ok')
    expect(slot0.cells.GENETIC.status).toBe('error')
    expect(slot0.status).toBe('error')
    expect(slot1.cells.QISKIT.status).toBe('warning')
    expect(slot1.cells.GENETIC).toBeUndefined()
    const tightness = slot1.cells.QISKIT.indicators.find((indicator) => indicator.key === 'capacity_tightness')
    expect(tightness).toMatchObject({ value: 0.95, failing: true })
  })

  it('lista los motivos de cada error y aviso', async () => {
    answerWith({ GREEDY: response(200, REPORTS.GREEDY), GENETIC: response(200, REPORTS.GENETIC), QISKIT: response(200, REPORTS.QISKIT) })
    const { validateSlots, validationMessages, validationSummary } = setup()

    await validateSlots()

    expect(validationMessages.value).toEqual([
      { slotId: 0, solver: 'GENETIC', level: 'error', code: 'PARAMETER_OUT_OF_RANGE', message: "Parameter 'populationSize' of solver GENETIC is 5 but minimum is 10" },
      { slotId: 1, solver: 'QISKIT', level: 'warning', code: 'QUANTUM_NOT_VIABLE', message: 'it will be solved with the classical fallback (PyVRP)' },
    ])
    expect(validationSummary.value).toEqual({ checked: 3, ok: 1, warning: 1, error: 1, failed: 0, noDepot: 0 })
  })

  it('una comprobación que no responde queda como fallida, sin tapar las demás', async () => {
    answerWith({
      GREEDY: response(200, REPORTS.GREEDY),
      GENETIC: response(503, { code: 'SERVICE_UNAVAILABLE' }),
      QISKIT: new Error('network down'),
    })
    const { validateSlots, validationRows } = setup()

    await validateSlots()

    const [slot0, slot1] = validationRows.value
    expect(slot0.cells.GREEDY.status).toBe('ok')
    expect(slot0.cells.GENETIC).toMatchObject({ status: 'failed', errors: [{ message: 'SERVICE_UNAVAILABLE' }] })
    expect(slot1.cells.QISKIT).toMatchObject({ status: 'failed', errors: [{ message: 'error.connection' }] })
  })

  it('una ranura sin unidad no se comprueba', async () => {
    const rows = [{ id: 0, totalCustomers: 1, instance: { customers: new Set(['C1']), depots: new Set() }, GREEDY: true }]
    const { validateSlots, validationRows } = setup({ rows })

    await validateSlots()

    expect(apiPost).not.toHaveBeenCalled()
    expect(validationRows.value[0].cells.GREEDY.status).toBe('noDepot')
  })

  it('al cambiar los parámetros o los grupos la comprobación deja de valer', async () => {
    answerWith({ GREEDY: response(200, REPORTS.GREEDY), GENETIC: response(200, REPORTS.GENETIC), QISKIT: response(200, REPORTS.QISKIT) })
    const { validateSlots, validationRows, solverParams, groups } = setup()

    await validateSlots()
    solverParams.value = [['GENETIC', [{ name: 'populationSize', value: 50 }]]]
    await nextTick()
    expect(validationRows.value).toEqual([])

    await validateSlots()
    groups.value = { clusters: [{ id: 9 }] }
    await nextTick()
    expect(validationRows.value).toEqual([])
  })
})
