export function today() {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Kolkata' }).format(new Date())
}

function validDate(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false
  const date = new Date(value)
  return Number.isFinite(date.getTime()) && date.toISOString().startsWith(value)
}

export function dateErrors(pickupDate, returnDate) {
  const errors = {}
  if (!validDate(pickupDate)) errors.pickupDate = 'Enter a valid pickup date.'
  else if (pickupDate < today()) errors.pickupDate = 'Choose today or later in India.'
  if (!validDate(returnDate)) errors.returnDate = 'Enter a valid return date.'
  else if (returnDate <= pickupDate) errors.returnDate = 'Return must be after pickup.'
  return errors
}

export function safeSearch(search) {
  if (typeof search !== 'string' || search.length > 2048) return ''
  const params = new URLSearchParams(search)
  const result = new URLSearchParams()
  const one = key => params.getAll(key).length === 1 ? params.get(key) : ''
  const pickup = one('pickupDate')
  const end = one('returnDate')
  if (!Object.keys(dateErrors(pickup, end)).length) {
    result.set('pickupDate', pickup)
    result.set('returnDate', end)
  }
  for (const key of ['vehicleType', 'q']) {
    const value = one(key).trim()
    if (value.length <= (key === 'q' ? 100 : 50) && /^[\p{L}\p{N}\p{M} .()+&\x27-]+$/u.test(value)
      && !/^[\w-]+\.[\w-]+\.[\w-]+$/.test(value)
      && !/^(bearer|password|token|redirect)\b/i.test(value)) result.set(key, value)
  }
  const price = one('maxPrice')
  if (/^\d{1,8}(\.\d{1,2})?$/.test(price) && Number(price) > 0) result.set('maxPrice', price)
  for (const key of ['page', 'size']) {
    const value = one(key)
    const page = key === 'page'
    if (/^\d{1,8}$/.test(value) && Number(value) >= (page ? 0 : 1)
      && Number(value) <= (page ? 21474835 : 100)) result.set(key, value)
  }
  return result.size ? '?' + result : ''
}

export function rentalDates(filters) {
  const { pickupDate, returnDate } = filters
  return pickupDate && returnDate ? '?' + new URLSearchParams({ pickupDate, returnDate }) : ''
}
