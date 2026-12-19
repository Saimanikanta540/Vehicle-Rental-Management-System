import { dateErrors } from '../routes/search'

export function duration(pickup, end) {
  if (Object.keys(dateErrors(pickup, end)).length) return 0
  return (Date.parse(end) - Date.parse(pickup)) / 86400000
}

// Price arrives as decimal text. Keep the complete multiplication in paise.
export function inr(rate, days = 1) {
  const [whole, fraction = ''] = rate.split('.')
  const paise = BigInt(whole + fraction.padEnd(2, '0')) * BigInt(days)
  const rest = paise % 100n
  return '₹' + (paise / 100n).toLocaleString('en-IN') + (rest ? '.' + String(rest).padStart(2, '0') : '')
}
