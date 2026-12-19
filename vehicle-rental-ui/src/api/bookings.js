import { validId } from './vehicles'
import { duration } from '../pages/rental'

function money(value) {
  return typeof value === 'string' && /^\d{1,8}\.\d{2}$/.test(value) && /[1-9]/.test(value)
}

export async function quoteBooking(client, { vehicleId, pickupDate, returnDate }, signal) {
  const days = duration(pickupDate, returnDate)
  if (!validId(vehicleId) || !days) throw new Error('Invalid rental')
  const { data, status } = await client.post('/bookings/quote', { vehicleId, pickupDate, returnDate }, { signal })
  if (status !== 200 || data?.vehicleId !== vehicleId || data.pickupDate !== pickupDate
    || data.returnDate !== returnDate || data.days !== days || data.currency !== 'INR'
    || !money(data.dailyRate) || !money(data.totalAmount)
    || BigInt(data.dailyRate.replace('.', '')) * BigInt(days) !== BigInt(data.totalAmount.replace('.', ''))) {
    throw new Error('Invalid quote')
  }
  return data
}

export function bookingAttempt(quote, vehicle) {
  const { vehicleId, pickupDate, returnDate, dailyRate, currency } = quote
  return {
    key: crypto.randomUUID(), quote, vehicle,
    body: { vehicleId, pickupDate, returnDate, expectedDailyRate: dailyRate, currency },
  }
}

function matches(booking, quote, userId) {
  return validId(booking?.bookingId) && booking.customerId === userId
    && ['vehicleId', 'pickupDate', 'returnDate', 'days', 'dailyRate', 'totalAmount', 'currency']
      .every(key => booking[key] === quote[key])
}

function validDeadline(value) {
  return typeof value === 'string' && /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d+)?Z$/.test(value)
    && Number.isFinite(Date.parse(value))
}

export async function createBooking(client, attempt, userId, signal) {
  const { data, status } = await client.post('/bookings', attempt.body, {
    signal, headers: { 'Idempotency-Key': attempt.key },
  })
  if (status !== 201 || !matches(data, attempt.quote, userId) || data.bookingStatus !== 'PENDING_PAYMENT'
    || !validDeadline(data.expiresAt)) throw new Error('Unconfirmed reservation')
  return data
}

// A replay returns the original 201 snapshot, even after cancellation or expiry.
export async function currentBooking(client, attempt, userId, signal) {
  const { bookingId, quote } = attempt
  if (!validId(bookingId)) throw new Error('Invalid booking ID')
  const { data, status } = await client.get('/bookings/' + bookingId, { signal })
  if (status !== 200 || !matches(data, quote, userId) || data.bookingId !== bookingId
    || !['PENDING_PAYMENT', 'EXPIRED', 'CANCELLED', 'CONFIRMED', 'PICKED_UP', 'RETURNED'].includes(data.bookingStatus)
    || !validDeadline(data.expiresAt)) {
    throw new Error('Unconfirmed booking status')
  }
  return data
}
