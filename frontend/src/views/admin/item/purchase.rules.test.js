import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import PurchasePanel from './panels/PurchasePanel.vue'

const purchaseApi = vi.hoisted(() => ({
  getLatestPurchaseAnalysis: vi.fn(),
  analyzePurchase: vi.fn(),
  getPurchaseRecommendations: vi.fn(),
  acceptPurchaseRecommendation: vi.fn(),
  rejectPurchaseRecommendation: vi.fn(),
  getPurchaseList: vi.fn(),
  getPurchaseMaterials: vi.fn(),
  addPurchaseLine: vi.fn(),
  updatePurchaseLine: vi.fn(),
  deletePurchaseLine: vi.fn(),
  exportPurchaseList: vi.fn(),
  closePurchaseList: vi.fn()
}))

const messageBox = vi.hoisted(() => ({
  confirm: vi.fn(),
  prompt: vi.fn()
}))

const download = vi.hoisted(() => ({ saveBlobFile: vi.fn() }))

vi.mock('@/api/item/purchase', () => purchaseApi)
vi.mock('@/utils/download', () => download)
vi.mock('element-plus', async (importOriginal) => {
  const original = await importOriginal()
  return {
    ...original,
    ElMessageBox: messageBox,
    ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() }
  }
})

const recommendation = {
  id: 'rec-1',
  runId: 'run-1',
  materialId: 'consumable-1',
  materialName: '二极管',
  specification: '1N4148',
  baseUnit: '个',
  issuedQuantity: 1000,
  returnedQuantity: 0,
  consumedQuantity: 1000,
  lostQuantity: 0,
  damagedQuantity: 0,
  outstandingIssueQuantity: 0,
  estimatedUsageQuantity: 1000,
  usageDays: 15,
  dailyUsageQuantity: 66.666667,
  targetStockQuantity: 2000,
  availableQuantity: 0,
  reservedQuantity: 0,
  cartQuantity: 0,
  recommendedQuantity: 2000,
  reasonText: '测试推荐理由',
  status: 'PENDING'
}

const emptyList = { id: 'list-1', listNo: 'JH2026112300001', status: 'OPEN', version: 0, lines: [] }

describe('进货清单页面', () => {
  beforeEach(() => {
    Object.values(purchaseApi).forEach((mock) => mock.mockReset())
    messageBox.confirm.mockReset()
    messageBox.prompt.mockReset()
    download.saveBlobFile.mockReset()
    purchaseApi.getLatestPurchaseAnalysis.mockResolvedValue({
      id: 'run-1', status: 'SUCCEEDED', evaluatedCount: 2, recommendedCount: 1,
      startedAt: '2026-11-23T01:00:00.000Z', finishedAt: '2026-11-23T01:00:01.000Z'
    })
    purchaseApi.getPurchaseRecommendations.mockResolvedValue([recommendation])
    purchaseApi.getPurchaseList.mockResolvedValue(emptyList)
    purchaseApi.getPurchaseMaterials.mockResolvedValue([
      { id: 'consumable-1', materialName: '二极管', materialType: 'CONSUMABLE', baseUnit: '个' },
      { id: 'asset-1', materialName: '示波器', materialType: 'FIXED_ASSET', baseUnit: '台' }
    ])
    messageBox.confirm.mockResolvedValue('confirm')
  })

  it('接受推荐后调用接受接口并刷新清单', async () => {
    purchaseApi.acceptPurchaseRecommendation.mockResolvedValue({
      ...emptyList,
      lines: [{
        id: 'line-1', materialId: 'consumable-1', materialName: '二极管',
        materialType: 'CONSUMABLE', baseUnit: '个', quantity: 2000,
        sourceType: 'RECOMMENDATION', version: 0
      }]
    })
    const wrapper = mount(PurchasePanel, {
      attachTo: document.body,
      global: { plugins: [ElementPlus], stubs: { ItemQuantityText: true } }
    })
    await flushPromises()

    const acceptButton = wrapper.findAll('button').find((button) => button.text() === '接受')
    await acceptButton.trigger('click')
    await flushPromises()

    expect(purchaseApi.acceptPurchaseRecommendation).toHaveBeenCalledWith('rec-1', {})
    expect(wrapper.findAllComponents({ name: 'ElInputNumber' })
      .some((input) => input.props('modelValue') === 2000)).toBe(true)
    expect(wrapper.text()).toContain('系统推荐')

    wrapper.unmount()
    document.body.innerHTML = ''
  })

  it('固定资产可通过手工选项加入清单而无需系统推荐', async () => {
    purchaseApi.addPurchaseLine.mockResolvedValue({
      ...emptyList,
      lines: [{
        id: 'line-asset', materialId: 'asset-1', materialName: '示波器',
        materialType: 'FIXED_ASSET', baseUnit: '台', quantity: 2,
        sourceType: 'MANUAL', version: 0
      }]
    })
    const wrapper = mount(PurchasePanel, {
      attachTo: document.body,
      global: { plugins: [ElementPlus], stubs: { ItemQuantityText: true } }
    })
    await flushPromises()

    const materialSelect = wrapper.findAllComponents({ name: 'ElSelect' }).at(-1)
    materialSelect.vm.$emit('focus', new FocusEvent('focus'))
    await flushPromises()
    materialSelect.vm.$emit('update:modelValue', 'asset-1')
    const quantityInput = wrapper.findComponent({ name: 'ElInputNumber' })
    quantityInput.vm.$emit('update:modelValue', 2)
    const addButton = wrapper.findAll('button').find((button) => button.text() === '加入清单')
    await addButton.trigger('click')
    await flushPromises()

    expect(purchaseApi.addPurchaseLine).toHaveBeenCalledWith({ materialId: 'asset-1', quantity: 2 })
    expect(wrapper.text()).toContain('示波器')
    expect(wrapper.text()).toContain('固定资产')

    purchaseApi.exportPurchaseList.mockResolvedValue({ blob: new Blob(['xlsx']), fileName: '进货清单_test.xlsx' })
    const exportButton = wrapper.findAll('button').find((button) => button.text() === '导出 Excel')
    await exportButton.trigger('click')
    await flushPromises()
    expect(purchaseApi.exportPurchaseList).toHaveBeenCalledOnce()
    expect(download.saveBlobFile).toHaveBeenCalledOnce()

    wrapper.unmount()
    document.body.innerHTML = ''
  })
})
