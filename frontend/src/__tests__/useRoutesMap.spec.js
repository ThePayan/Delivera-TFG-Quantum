import { beforeEach, describe, expect, it, vi } from 'vitest'

// Capa mínima con lo que se usa de Leaflet: saber qué hay dentro y si está puesta.
function fakeLayer() {
  const layer = {
    children: [],
    addTo: (parent) => { parent.children.push(layer); layer.parent = parent; return layer },
    remove: () => { layer.parent.children = layer.parent.children.filter((child) => child !== layer) },
    clearLayers: () => { layer.children = [] },
  }
  return layer
}

const osrmAnswers = []
vi.mock('@/composables/useDeliveraMap', () => ({
  initLayer: () => fakeLayer(),
  addMarker: () => fakeLayer(),
  addlayer: (overlay, layer, name) => overlay.entries.push({ layer, name }),
  addFmsRoute: (_layer, { useDataFunction }) => new Promise((resolve) => {
    osrmAnswers.push((distance) => { useDataFunction({ routes: [{ distance, duration: 60 }] }); resolve() })
  }),
}))
vi.mock('leaflet', () => ({ default: {} }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))
vi.mock('vue-router', () => ({ useRouter: () => ({}) }))

const { useRoutesMap } = await import('@/composables/useRoutesMap')

describe('useRoutesMap — rutas de cada solver', () => {
  let map, layerOverlay, utils
  const flush = () => new Promise((resolve) => setTimeout(resolve))
  const draw = () => utils.drawRoutes({
    map, layerOverlay, slotId: 0, solverType: 'GREEDY',
    customers: [{ id: 'c1', lat: 1, lng: 1 }], depots: [{ id: 'd1', lat: 0, lng: 0 }],
    routes: [{ vehicleId: 'v1', depotId: 'd1', stops: ['c1'] }],
  })

  beforeEach(() => {
    osrmAnswers.length = 0
    map = { children: [] }
    layerOverlay = {
      entries: [],
      removeLayer: (layer) => { layerOverlay.entries = layerOverlay.entries.filter((entry) => entry.layer !== layer) },
    }
    utils = useRoutesMap()
  })

  it('las rutas salen en el mapa la primera vez que se ejecuta', () => {
    draw()

    expect(map.children).toHaveLength(1)
    expect(map.children[0].children).toHaveLength(1)
    expect(layerOverlay.entries).toHaveLength(1)
  })

  it('al repetir un solver se sustituyen sus rutas y no se duplica la capa', () => {
    draw()
    draw()

    expect(map.children).toHaveLength(1)
    expect(map.children[0].children).toHaveLength(1)
    expect(layerOverlay.entries).toHaveLength(1)
  })

  it('al cambiar los datos se quitan las rutas y se ignora la distancia que llega tarde', async () => {
    draw()
    utils.clearSolutions({ layerOverlay })
    osrmAnswers[0](1000)
    await flush()

    expect(map.children).toEqual([])
    expect(layerOverlay.entries).toEqual([])
    expect(utils.realCostBySlot.value).toEqual({})
  })

  it('guarda la distancia real cuando la solución sigue vigente', async () => {
    draw()
    osrmAnswers[0](1000)
    await flush()

    expect(utils.realCostBySlot.value[0].GREEDY).toEqual({ distance: 1000, duration: 60 })
  })
})
