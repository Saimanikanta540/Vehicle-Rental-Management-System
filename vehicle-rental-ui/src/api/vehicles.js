import { safeSearch } from '../routes/search'

export function validId(id) {
  return typeof id === 'string' && /^[1-9]\d{0,18}$/.test(id)
    && (id.length < 19 || id <= '9223372036854775807')
}

function validVehicle(vehicle) {
  return validId(vehicle?.vehicleId)
    && vehicle.currency === 'INR' && typeof vehicle.pricePerDay === 'string'
    && /^\d{1,8}(\.\d{1,2})?$/.test(vehicle.pricePerDay) && /[1-9]/.test(vehicle.pricePerDay)
    && ['vehicleName', 'vehicleType', 'registrationNumber', 'availabilityStatus']
      .every(key => typeof vehicle[key] === 'string')
}

export async function getVehicles(client, search, signal) {
  const filters = Object.fromEntries(new URLSearchParams(safeSearch(search)))
  const params = { page: 0, size: 6, ...filters, availabilityStatus: 'AVAILABLE' }
  const { data } = await client.get('/vehicles', { params, signal })
  if (!Array.isArray(data?.items) || !data.items.every(validVehicle)
    || !Number.isSafeInteger(data.total) || data.total < 0
    || data.page !== Number(params.page) || data.size !== Number(params.size)) {
    throw new Error('Invalid vehicle results')
  }
  return data
}

export async function getVehicle(client, id, search, signal) {
  if (!validId(id)) throw Object.assign(new Error('Invalid vehicle ID'), { status: 404 })
  const { pickupDate, returnDate } = Object.fromEntries(new URLSearchParams(safeSearch(search)))
  const params = pickupDate ? { pickupDate, returnDate } : {}
  const { data } = await client.get('/vehicles/' + id, { params, signal })
  if (!validVehicle(data) || data.vehicleId !== id) throw new Error('Invalid vehicle details')
  return data
}
