import { describe, it, expect, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import PrimeVue from 'primevue/config'

vi.mock('vue-i18n', () => ({
  useI18n: () => ({ t: (key) => key, locale: { value: 'es' } }),
}))

import ParamsRender from '@/components/paramsRenderer/ParamsRender.vue'

function render(param) {
  return mount(ParamsRender, { props: { params: [{ enabled: true, ...param }] }, global: { plugins: [PrimeVue] } })
}

describe('ParamsRender', () => {
  it('un parámetro sin valor por defecto aparece como automático y vacío', () => {
    const wrapper = render({ name: 'seed', type: 'INTEGER', minimum: 0, maximum: 1000, default: null, value: null })

    expect(wrapper.text()).toContain('common.defaultValue: common.automatic')
    expect(wrapper.find('input').element.value).toBe('')
  })

  it('un valor por defecto 0 se muestra como 0', () => {
    const wrapper = render({ name: 'maxLevels', type: 'INTEGER', minimum: 0, maximum: 1000, default: 0, value: 0 })

    expect(wrapper.text()).toContain('common.defaultValue: 0')
    expect(wrapper.find('input').element.value).toBe('0')
  })
})
