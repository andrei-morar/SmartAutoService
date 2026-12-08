import axios from 'axios'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || 'http://localhost:8080/api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

export function setAccessToken(token) {
  if (token) api.defaults.headers.common.Authorization = `Bearer ${token}`
  else delete api.defaults.headers.common.Authorization
}

export function getAccessToken() {
  return sessionStorage.getItem('accessToken') || ''
}

export function getErrorMessage(error) {
  const data = error?.response?.data
  if (typeof data === 'string' && data.trim()) return data
  if (data?.message) return data.message
  if (data?.error) return data.error
  if (error?.code === 'ECONNABORTED') return 'The server took too long to respond. Please try again.'
  if (!error?.response) return 'Cannot reach the service API. Check that the backend is running and try again.'
  return `Request failed (${error.response.status}). Please check the details and retry.`
}

export const apiService = {
  login: async (payload) => (await api.post('/auth/login', payload)).data,
  me: async () => (await api.get('/auth/me')).data,
  decodeVin: async (vin, consent) =>
    (await api.post('/vehicles/decode-vin', { vin, consent }, { timeout: 10000 })).data,
  list: async (resource) => (await api.get(`/${resource}`)).data,
  create: async (resource, payload) => (await api.post(`/${resource}`, payload)).data,
  update: async (resource, id, payload) => (await api.put(`/${resource}/${id}`, payload)).data,
  remove: async (resource, id) => (await api.delete(`/${resource}/${id}`)).data,
  analyze: async (appointmentId, payload) =>
    (await api.post(`/diagnostics/ai-analyze/${appointmentId}`, payload, { timeout: 120000 })).data,
  command: async (command, reportId) =>
    (await api.post('/diagnostics/command', { command, reportId }, { timeout: 120000 })).data,
  assignPart: async (reportId, partId, quantity) =>
    (await api.post(`/work-orders/${reportId}/assign-part`, { partId, quantity })).data,
  finalize: async (appointmentId, payload) =>
    (await api.post(`/appointments/${appointmentId}/finalize`, payload)).data,
}

export default api
