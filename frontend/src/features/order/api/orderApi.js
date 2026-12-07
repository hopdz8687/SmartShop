import { apiClient } from '@/services/apiClient'

export const orderApi = {
  async previewCheckout(payload) {
    const res = await apiClient.post('/orders/checkout-preview', payload)
    return res.data
  },

  async checkout(payload) {
    const res = await apiClient.post('/orders', payload)
    return res.data
  },

  async getMyOrders({ page = 0, size = 10 } = {}) {
    const res = await apiClient.get('/orders/my', { params: { page, size } })
    return res.data
  },

  async getMySellerOrders({ page = 0, size = 10, statusGroup = 'ALL' } = {}) {
    const params = { page, size }
    if (statusGroup && statusGroup !== 'ALL') {
      params.statusGroup = statusGroup
    }
    const res = await apiClient.get('/orders/my/seller-orders', { params })
    return res.data
  },

  async getOrderDetail(id) {
    const res = await apiClient.get(`/orders/${id}`)
    return res.data
  },

  async getSellerOrders({ page = 0, size = 10, statusGroup = 'ALL' } = {}) {
    const params = { page, size }
    if (statusGroup && statusGroup !== 'ALL') {
      params.statusGroup = statusGroup
    }
    const res = await apiClient.get('/seller/orders', { params })
    return res.data
  },

  async getSellerOrderStatusCounts() {
    const res = await apiClient.get('/seller/orders/status-counts')
    return res.data
  },

  async getSellerOrderDetail(id) {
    const res = await apiClient.get(`/seller/orders/${id}`)
    return res.data
  },

  async confirmSellerOrder(id) {
    const res = await apiClient.put(`/seller/orders/${id}/confirm`)
    return res.data
  },

  async startProcessingSellerOrder(id) {
    const res = await apiClient.put(`/seller/orders/${id}/processing`)
    return res.data
  },

  async shipSellerOrder(id, payload) {
    const res = await apiClient.put(`/seller/orders/${id}/ship`, payload)
    return res.data
  },

  async getSellerOrderShipment(id) {
    const res = await apiClient.get(`/seller/orders/${id}/shipment`)
    return res.data
  },

  async getShippingProviders() {
    const res = await apiClient.get('/shipping-providers')
    return res.data
  },

  async getAdminPendingShipments({ page = 0, size = 10, keyword } = {}) {
    const params = { page, size }
    if (keyword && keyword.trim()) {
      params.keyword = keyword.trim()
    }
    const res = await apiClient.get('/admin/shipments/pending-delivery', { params })
    return res.data
  },

  async confirmShipmentDelivered(shipmentId) {
    const res = await apiClient.put(`/admin/shipments/${shipmentId}/delivered`)
    return res.data
  },

  async getAdminPendingCodPayments({ page = 0, size = 10, keyword } = {}) {
    const params = { page, size }
    if (keyword && keyword.trim()) {
      params.keyword = keyword.trim()
    }
    const res = await apiClient.get('/admin/payments/pending', { params })
    return res.data
  },

  async markPaymentPaid(id, payload = {}) {
    const res = await apiClient.put(`/admin/payments/${id}/mark-paid`, payload)
    return res.data
  },

  async cancelSellerOrderByCustomer(sellerOrderId, payload = {}) {
    const res = await apiClient.put(`/seller-orders/${sellerOrderId}/cancel`, payload)
    return res.data
  },

  async cancelSellerOrderBySeller(sellerOrderId, payload = {}) {
    const res = await apiClient.put(`/seller/orders/${sellerOrderId}/cancel`, payload)
    return res.data
  },
}
