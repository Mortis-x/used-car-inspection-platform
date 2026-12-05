import request from './request'

export function listVehicles(params) {
  return request.get('/vehicles', { params })
}

export function getVehicle(id) {
  return request.get(`/vehicles/${id}`)
}

export function createVehicle(data) {
  return request.post('/vehicles', data)
}

export function updateVehicle(id, data) {
  return request.put(`/vehicles/${id}`, data)
}

export function importVehicles(rows) {
  return request.post('/vehicles/import', { rows })
}

export function setVehicleEnabled(id, payload) {
  return request.put('/vehicles/' + id + '/enabled', payload)
}

export function listMaintenance(vehicleId) {
  return request.get(`/vehicles/${vehicleId}/maintenance`)
}

export function addMaintenance(vehicleId, data) {
  return request.post(`/vehicles/${vehicleId}/maintenance`, data)
}

export function updateMaintenance(vehicleId, recordId, data) {
  return request.put(`/vehicles/${vehicleId}/maintenance/${recordId}`, data)
}
