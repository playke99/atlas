import request from '../request'

const stringId = (id) => String(id)

export function getLatestPurchaseAnalysis() {
  return request.get('/item/purchase/analysis/latest')
}

export function analyzePurchase() {
  return request.post('/item/purchase/analysis')
}

export function getPurchaseRecommendations(params) {
  return request.get('/item/purchase/recommendations', { params })
}

export function acceptPurchaseRecommendation(id, data = {}) {
  return request.post(`/item/purchase/recommendations/${stringId(id)}/accept`, data)
}

export function rejectPurchaseRecommendation(id, data = {}) {
  return request.post(`/item/purchase/recommendations/${stringId(id)}/reject`, data)
}

export function getPurchaseList() {
  return request.get('/item/purchase/list')
}

export function getPurchaseMaterials(params) {
  return request.get('/item/purchase/materials', { params })
}

export function addPurchaseLine(data) {
  return request.post('/item/purchase/list/lines', data)
}

export function updatePurchaseLine(id, data) {
  return request.put(`/item/purchase/list/lines/${stringId(id)}`, data)
}

export function deletePurchaseLine(id, version) {
  return request.delete(`/item/purchase/list/lines/${stringId(id)}`, { params: { version } })
}

export function exportPurchaseList() {
  return request.get('/item/purchase/list/export', { responseType: 'blob', timeout: 60000 })
}

export function closePurchaseList() {
  return request.post('/item/purchase/list/close')
}
