import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation, useNavigate } from 'react-router-dom'
import { expect, test, vi } from 'vitest'
import App from '../App'
import ThemeProvider from '../context/ThemeProvider'
import AuthProvider from '../context/AuthProvider'
import { useAuth } from '../context/auth'
import { response, rejection, token } from '../test/session'

const vehicleId = '9007199254740993'
const bookingId = '9007199254740995'
const dates = { pickupDate: '2099-03-01', returnDate: '2099-03-04' }
const path = '/booking/' + vehicleId + '?' + new URLSearchParams(dates)
const car = { vehicleId, vehicleName: 'Test vehicle', vehicleType: 'Utility', registrationNumber: 'QA 42',
  currency: 'INR', pricePerDay: '1000.00', availabilityStatus: 'AVAILABLE' }
const quote = { vehicleId, ...dates, days: 3, currency: 'INR', dailyRate: '1040.35', totalAmount: '3121.05' }
const booking = { ...quote, customerId: '42', bookingId, bookingStatus: 'PENDING_PAYMENT',
  expiresAt: '2099-02-01T10:00:00Z', version: 0, paymentId: null }
const confirm = 'Confirm and Continue to Payment'
const click = async text => fireEvent.click(await screen.findByRole('button', { name: text }))

function setup({ url = path, vehicle = car, price, create, current } = {}) {
  let auth
  let location
  let navigate
  function Probe() {
    const session = useAuth()
    const route = useLocation()
    const go = useNavigate()
    return <button onClick={() => { auth = session; location = route; navigate = go }}>Inspect</button>
  }
  const view = render(<MemoryRouter initialEntries={[url]}><ThemeProvider><AuthProvider>
    <Probe /><App />
  </AuthProvider></ThemeProvider></MemoryRouter>)
  function inspect() {
    fireEvent.click(screen.getByText('Inspect'))
    return { auth, location }
  }
  const { client, signIn } = inspect().auth
  let activeRole
  const requests = vi.fn(async config => {
    if (config.url === '/vehicles/' + vehicleId) return response(config, vehicle)
    if (config.url === '/bookings/quote') return price ? price(config) : response(config, quote)
    if (config.url === '/bookings') return create ? create(config) : response(config, booking, 201)
    if (config.url === '/bookings/' + bookingId) return current ? current(config) : response(config, booking)
    throw new Error('Unexpected endpoint')
  })
  client.defaults.adapter = config => config.url === '/auth/login'
    ? Promise.resolve(response(config, token(activeRole))) : requests(config)
  return { ...view, client, inspect, requests, go: to => act(() => navigate(to)),
    login: (role = 'CUSTOMER') => { activeRole = role; return act(() => signIn({})) },
    creations: () => requests.mock.calls.map(([c]) => c).filter(c => c.url === '/bookings') }
}

test('login restores the window, quotes via Gateway and creates only after explicit confirmation', async () => {
  const { inspect, requests, client, login, creations } = setup()
  expect(inspect().location.pathname).toBe('/login')
  expect(requests).not.toHaveBeenCalled()
  await login()
  await screen.findByText('₹3,121.05')
  expect(screen.getByText('Test vehicle')).toBeVisible()
  expect(requests).toHaveBeenCalledTimes(2)
  const [config] = requests.mock.calls[1]
  expect(client.getUri(config)).toBe('http://localhost:8540/api/bookings/quote')
  expect(config.method).toBe('post')
  expect(config.headers.has('Authorization')).toBe(true)
  expect(config.headers.has('Idempotency-Key')).toBe(false)
  expect(JSON.parse(config.data)).toEqual({ vehicleId, ...dates })
  expect(creations()).toHaveLength(0)
  await click(confirm)
  await waitFor(() => expect(inspect().location.pathname).toBe('/payment/' + bookingId))
  const [created] = creations()
  expect(created.method).toBe('post')
  expect(JSON.parse(created.data)).toEqual({ vehicleId, ...dates, expectedDailyRate: '1040.35', currency: 'INR' })
  expect(created.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
  expect(requests.mock.calls.map(([c]) => c.url)).toEqual(['/vehicles/' + vehicleId, '/bookings/quote', '/bookings', '/bookings/' + bookingId])
  expect(inspect().location.search).toBe('')
})

test.each(['ADMIN', 'STAFF'])('%s cannot quote a customer rental', async role => {
  const { login, go, requests } = setup()
  await login(role)
  go(path)
  await screen.findByText('Access denied')
  expect(requests).not.toHaveBeenCalled()
})

test.each(['/booking/0', '/booking/abc', path.replace(vehicleId, '9223372036854775808'),
  '/booking/2', path + '&pickupDate=2099-03-01', path + '&returnDate=2099-03-04',
  path.replace('03-01', '02-29'), path.replace('2099-03-01', '2000-01-01'), path.replace('03-04', '03-01'),
  path.replace('03-04', '02-25'), path + '&other=true'])('invalid rental cannot quote %s', async url => {
  const { login, go, requests } = setup({ url: '/' })
  await login()
  go(url)
  expect(await screen.findByRole('alert')).toBeVisible()
  expect(screen.queryByText(confirm)).toBeNull()
  expect(requests).not.toHaveBeenCalled()
})

test.each([{ vehicleId: '2' }, { pickupDate: '2099-03-02' }, { returnDate: '2099-04-04' },
  { days: 4 }, { currency: 'USD' }, { dailyRate: '0.00' }, { totalAmount: '3121.06' }, { totalAmount: null }])(
  'rejects inconsistent quote %j', async patch => {
    const { login, creations } = setup({ price: c => response(c, { ...quote, ...patch }) })
    await login()
    expect(await screen.findByRole('alert')).toBeVisible()
    expect(screen.queryByText(confirm)).toBeNull()
    expect(creations()).toHaveLength(0)
  },
)

test('non-operational vehicle cannot request a quote', async () => {
  const { login, requests } = setup({ vehicle: { ...car, availabilityStatus: 'MAINTENANCE' } })
  await login()
  expect(await screen.findByRole('alert')).toHaveTextContent(/no longer available/)
  expect(requests).toHaveBeenCalledOnce()
})

test('quote loading contains no price and an obsolete window cannot replace a newer one', async () => {
  let finish
  const { login, go, requests } = setup({ price: c => JSON.parse(c.data).returnDate === dates.returnDate
    ? new Promise(resolve => { finish = () => resolve(response(c, quote)) })
    : response(c, { ...quote, days: 4, returnDate: '2099-03-05', totalAmount: '4161.40' }) })
  await login()
  await screen.findByText(/Requesting your quote/)
  expect(screen.queryByText(/₹/)).toBeNull()
  go(path.replace('03-04', '03-05'))
  await screen.findByText('₹4,161.40')
  expect(requests.mock.calls[1][0].signal.aborted).toBe(true)
  await act(async () => finish())
  expect(screen.queryByText('₹3,121.05')).toBeNull()
})

test('quote service failure requires explicit retry', async () => {
  const price = vi.fn().mockImplementationOnce(c => { throw rejection(c, 503) }).mockImplementation(c => response(c, quote))
  const { login } = setup({ price })
  await login()
  await screen.findByRole('alert')
  expect(price).toHaveBeenCalledOnce()
  await click('Refresh quote')
  await screen.findByText(confirm)
})

test('duplicate clicks cannot create twice and late success after sign-out cannot navigate', async () => {
  let finish
  const { login, creations, inspect } = setup({ create: c => new Promise(resolve => {
    finish = () => resolve(response(c, booking, 201))
  }) })
  await login()
  const button = await screen.findByText(confirm)
  act(() => { button.click(); button.click() })
  await waitFor(() => expect(creations()).toHaveLength(1))
  expect(button).toBeDisabled()
  expect(screen.queryByText('Change dates')).toBeNull()
  act(() => inspect().auth.signOut())
  expect(creations()[0].signal.aborted).toBe(true)
  await login('ADMIN')
  await act(async () => finish())
  expect(inspect().location.pathname).toBe('/admin')
})

test('price change invalidates the quote and requires a new confirmation and key', async () => {
  const updated = { ...quote, dailyRate: '1100.00', totalAmount: '3300.00' }
  const price = vi.fn().mockImplementationOnce(c => response(c, quote)).mockImplementation(c => response(c, updated))
  const create = vi.fn().mockImplementationOnce(c => { throw rejection(c, 409, { code: 'PRICE_CHANGED' }) })
    .mockImplementation(c => response(c, { ...booking, ...updated }, 201))
  const { login, creations } = setup({ price, create, current: c => response(c, { ...booking, ...updated }) })
  await login()
  await click(confirm)
  await screen.findByText(/daily rate changed/)
  expect(screen.queryByText(confirm)).toBeNull()
  await click('Refresh quote')
  await screen.findByText('₹3,300')
  expect(creations()).toHaveLength(1)
  await click(confirm)
  await screen.findByText('Booking Payment')
  const [a, b] = creations()
  expect(b.headers.get('Idempotency-Key')).not.toBe(a.headers.get('Idempotency-Key'))
  expect(JSON.parse(b.data).expectedDailyRate).toBe('1100.00')
})

test.each(['OVERLAP', 'FLEET_CONFLICT', 'NOT_AVAILABLE', 'PROFILE_REQUIRED', 'KEY_REUSED'])(
  'definitive conflict %s removes stale confirmation', async code => {
    const { login, creations } = setup({ create: c => { throw rejection(c, 409, { code }) } })
    await login()
    await click(confirm)
    await screen.findByRole('alert')
    expect(screen.queryByText(confirm)).toBeNull()
    expect(screen.getByText('Back to Vehicle Details')).toBeVisible()
    expect(creations()).toHaveLength(1)
  },
)

test.each(['ERR_NETWORK', 'ECONNABORTED', 'BUSY', 'UNAVAILABLE'])('uncertain %s preserves exact attempt until explicit retry', async code => {
  const create = vi.fn().mockImplementationOnce(c => {
    if (code === 'BUSY' || code === 'UNAVAILABLE') throw rejection(c, code === 'BUSY' ? 409 : 503, { code })
    throw Object.assign(new Error(), { code })
  }).mockImplementation(c => response(c, booking, 201))
  const { login, creations } = setup({ create })
  await login()
  await click(confirm)
  await screen.findByText('Retry same request')
  expect(creations()).toHaveLength(1)
  await click('Retry same request')
  await screen.findByText('Booking Payment')
  const [a, b] = creations()
  expect(a.data).toBe(b.data)
  expect(a.headers.get('Idempotency-Key')).toBe(b.headers.get('Idempotency-Key'))
})

test('leaving an in-flight attempt blocks changed dates and recovers the original key', async () => {
  const create = vi.fn().mockImplementationOnce(() => new Promise(() => {})).mockImplementation(c => response(c, booking, 201))
  const { login, go, creations } = setup({ create })
  await login()
  await click(confirm)
  await waitFor(() => expect(creations()).toHaveLength(1))
  go(path.replace('03-04', '03-05'))
  expect(creations()[0].signal.aborted).toBe(true)
  fireEvent.click(await screen.findByText('Review earlier request'))
  await click('Retry same request')
  await screen.findByText('Booking Payment')
  expect(creations()[0].headers.get('Idempotency-Key')).toBe(creations()[1].headers.get('Idempotency-Key'))
})

test.each([{ bookingStatus: 'EXPIRED' }, { expiresAt: '2020-01-01T00:00:00Z' }, { bookingStatus: 'CANCELLED' },
  { bookingStatus: 'CONFIRMED' }])('stale creation snapshot cannot override current %j', async patch => {
  const { login, inspect } = setup({ current: c => response(c, { ...booking, ...patch }) })
  await login()
  await click(confirm)
  await screen.findByText(/expired|no longer awaiting/)
  expect(inspect().location.pathname).toBe('/booking/' + vehicleId)
  expect(screen.queryByText(confirm)).toBeNull()
})

test('known ID status retry never resubmits creation', async () => {
  const current = vi.fn().mockImplementationOnce(c => { throw rejection(c, 503) }).mockImplementation(c => response(c, booking))
  const { login, creations } = setup({ current })
  await login()
  await click(confirm)
  await click('Check reservation status')
  await screen.findByText('Booking Payment')
  expect(creations()).toHaveLength(1)
  expect(current).toHaveBeenCalledTimes(2)
})

test.each([401, 403])('protected %i preserves the session only for forbidden access', async status => {
  const { login, inspect } = setup({ create: c => { throw rejection(c, status) } })
  await login()
  await click(confirm)
  await screen.findByText(status === 401 ? 'Session expired' : /permission to book/)
  expect(inspect().auth.authenticated).toBe(status === 403)
})
