import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import FloatingPanel from '@/components/windows/FloatingPanel.vue'

const MAP = { clientWidth: 1000, clientHeight: 700 }
const PANEL = { width: 500, height: 400 }

let wrapper

async function mountPanel() {
  let zIndex = 100
  wrapper = mount(FloatingPanel, {
    props: { panelId: 'Routing', title: 'Rutas', initialX: 300, initialY: 80, startMinimized: false },
    global: {
      provide: {
        registerPanel: () => {}, minimizePanel: () => {}, panels: [], getNextZIndex: () => ++zIndex,
      },
    },
  })
  await nextTick()
  await nextTick()
}

const panel = () => wrapper.find('.floating-panel')
const position = () => ({ left: panel().element.style.left, top: panel().element.style.top })
const toggleMaximized = () => wrapper.findAll('.floating-panel-action')[1].trigger('click')

async function drag(from, to) {
  await wrapper.find('.floating-panel-header').trigger('mousedown', { clientX: from.x, clientY: from.y })
  window.dispatchEvent(new MouseEvent('mousemove', { clientX: to.x, clientY: to.y }))
  window.dispatchEvent(new MouseEvent('mouseup'))
  await nextTick()
}

describe('FloatingPanel', () => {
  beforeEach(async () => {
    // jsdom no calcula tamaños: se fijan los del mapa y los de la ventana pequeña.
    vi.spyOn(HTMLElement.prototype, 'offsetParent', 'get').mockReturnValue(MAP)
    vi.spyOn(HTMLElement.prototype, 'offsetWidth', 'get').mockReturnValue(PANEL.width)
    vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockReturnValue(PANEL.height)
    await mountPanel()
  })

  afterEach(() => {
    wrapper.unmount()
    vi.restoreAllMocks()
  })

  it('la ventana pequeña se mueve sin salirse del mapa', async () => {
    await drag({ x: 310, y: 90 }, { x: 410, y: 140 })
    expect(position()).toEqual({ left: '400px', top: '130px' })
    await drag({ x: 410, y: 140 }, { x: 5000, y: 5000 })
    expect(position()).toEqual({ left: '500px', top: '300px' })
    await drag({ x: 510, y: 310 }, { x: -5000, y: -5000 })
    expect(position()).toEqual({ left: '0px', top: '0px' })
  })

  it('ampliada no conserva la posición de la ventana pequeña', async () => {
    await toggleMaximized()
    expect(panel().classes()).toContain('maximized')
    expect(position()).toEqual({ left: '', top: '' })
  })

  it('ampliada no se arrastra y al reducirla vuelve a su sitio', async () => {
    await toggleMaximized()
    await drag({ x: 100, y: 20 }, { x: 250, y: 220 })
    expect(position()).toEqual({ left: '', top: '' })
    await toggleMaximized()
    await nextTick()
    expect(position()).toEqual({ left: '300px', top: '80px' })
  })
})
