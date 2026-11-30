import { describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import MaterialCatalogCart from './MaterialCatalogCart.vue'
import { setMaterialQuantity } from './materialCart.rules'
import { buildPlanPayload, getPlanLinesError, normalizePlanLines } from './plan.rules'

function planMaterial(changes = {}) {
  return {
    materialId: 10,
    materialName: '试剂',
    specification: '500ml',
    materialType: 'CONSUMABLE',
    quantityMode: 'DECIMAL',
    baseUnit: '瓶',
    ownedQuantity: 2,
    ...changes
  }
}

function setPlanQuantity(lines, material, quantity) {
  return setMaterialQuantity(lines, material, quantity, {
    mode: 'plan',
    quantityField: 'defaultQuantity'
  })
}

describe('方案目录数量直填规则', () => {
  it('填写数量直接加入或更新物料，不重复累加并移除空初始行', () => {
    const initial = [{ materialId: '', defaultQuantity: null }]
    const added = setPlanQuantity(initial, planMaterial(), '1')
    const updated = setPlanQuantity(added.lines, planMaterial(), '3')

    expect(added.error).toBe('')
    expect(updated.error).toBe('')
    expect(updated.lines).toHaveLength(1)
    expect(updated.lines[0]).toMatchObject({
      materialId: '10',
      materialName: '试剂',
      defaultQuantity: 3
    })
    expect(getPlanLinesError(updated.lines)).toBe('')
    expect(initial).toEqual([{ materialId: '', defaultQuantity: null }])
  })

  it('默认数量允许超过保有量，清空数量即移除物料', () => {
    const material = planMaterial({ ownedQuantity: 0 })
    const added = setPlanQuantity([], material, 20)
    const updated = setPlanQuantity(added.lines, material, 25)

    expect(added.error).toBe('')
    expect(added.lines[0].defaultQuantity).toBe(20)
    expect(updated.error).toBe('')
    expect(updated.lines[0].defaultQuantity).toBe(25)
    expect(setPlanQuantity(updated.lines, material, null)).toEqual({ lines: [], error: '' })
  })

  it.each([
    { label: '耗材', materialType: 'CONSUMABLE' },
    { label: '固定资产', materialType: 'FIXED_ASSET' }
  ])('$label默认数量必须为整数且不限制为保有量', ({ materialType }) => {
    const material = planMaterial({ materialType, ownedQuantity: 1 })

    expect(setPlanQuantity([], material, 1.5).error)
      .toBe('物料「试剂」的默认数量必须为整数')
    expect(getPlanLinesError([{ ...material, defaultQuantity: 1.5 }]))
      .toBe('物料「试剂」的默认数量必须为整数')
    expect(setPlanQuantity([], material, 2).error).toBe('')
  })

  it.each([0, -1])('默认数量必须为正数：%s', (quantity) => {
    expect(setPlanQuantity([], planMaterial(), quantity).error).toContain('有效默认数量')
    expect(getPlanLinesError([{ ...planMaterial(), defaultQuantity: quantity }])).toContain('有效默认数量')
  })

  it('有效默认数量直填即加入购物车且不再显示添加入口', async () => {
    const wrapper = mount(MaterialCatalogCart, {
      props: {
        mode: 'plan',
        active: true,
        quantityField: 'defaultQuantity',
        loadCatalog: async () => ({
          records: [planMaterial({ ownedQuantity: 2 })],
          total: 1
        })
      },
      global: {
        plugins: [ElementPlus],
        stubs: { MaterialLinesEditor: true, ItemQuantityText: true }
      }
    })

    await flushPromises()
    wrapper.findComponent({ name: 'ElInputNumber' }).vm.$emit('update:modelValue', 2)
    await flushPromises()

    expect(wrapper.emitted('update:modelValue')[0][0]).toMatchObject([{
      materialId: '10',
      defaultQuantity: 2
    }])
    expect(wrapper.findAll('th').map((th) => th.text())).not.toContain('操作')
    expect(wrapper.findAll('button').map((button) => button.text())).not.toContain('添加')
    expect(wrapper.findComponent({ name: 'MaterialLinesEditor' }).props('allowAdd')).toBe(false)
  })
})

describe('方案编辑与保存规则', () => {
  it('空购物车会被保存校验拦截', () => {
    expect(getPlanLinesError([])).toBe('请至少添加一项方案物料')
  })

  it('编辑回显 defaultQuantity，空方案不自动补空白行', () => {
    expect(normalizePlanLines([{
      materialId: 10,
      materialName: '试剂',
      materialType: 'CONSUMABLE',
      baseUnit: '瓶',
      defaultQuantity: '1.25'
    }])).toEqual([{
      materialId: '10',
      materialName: '试剂',
      materialType: 'CONSUMABLE',
      quantityMode: '',
      baseUnit: '瓶',
      specification: '',
      defaultQuantity: 1.25
    }])
    expect(normalizePlanLines([])).toEqual([])
  })

  it('保存 DTO 仅包含原方案字段和物料默认数量', () => {
    const payload = buildPlanPayload({
      planName: '  电路实验  ',
      enabled: '0',
      remark: '   '
    }, [{
      materialId: 10,
      materialName: '不提交的名称',
      defaultQuantity: '2',
      ownedQuantity: 1
    }])

    expect(payload).toEqual({
      planName: '电路实验',
      enabled: 0,
      remark: undefined,
      lines: [{ materialId: '10', defaultQuantity: 2 }]
    })
  })
})
