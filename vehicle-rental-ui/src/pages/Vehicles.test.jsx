import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation, useNavigate } from 'react-router-dom'
import { expect, test, vi } from 'vitest'
import App from '../App'
import ThemeProvider from '../context/ThemeProvider'
import AuthProvider from '../context/AuthProvider'
import { useAuth } from '../context/auth'
import { response, rejection, token } from '../test/session'
import { duration, inr } from './rental'
import { getVehicle } from '../api/vehicles'

const car = {
  vehicleId: '9007199254740993', vehicleName: 'Test Touring', vehicleType: 'Utility',
  currency: 'INR', pricePerDay: '1040.35', version: 1, availabilityStatus: 'AVAILABLE', registrationNumber: 'QA 123',
}
const detail = '/vehicles/' + car.vehicleId
const dates = '?pickupDate=2099-03-01&returnDate=2099-03-04'
const page = { page: 0, size: 6, total: 1, items: [car] }
const button = name => screen.getByRole('button', { name })
const change = (name, value) => fireEvent.change(document.querySelector('[name=' + name + ']'), { target: { value } })

async function start(path, handle, role = 'CUSTOMER') {
  let auth
  let location
  const requests = vi.fn(handle)
  function Probe() {
    const current = useAuth()
    const route = useLocation()
    const go = useNavigate()
    return <>
      <button onClick={() => { auth = current; location = route }}>Inspect</button>
      <button onClick={() => go(-1)}>Back</button>
      <button onClick={() => go(1)}>Forward</button>
      <button onClick={() => go(path)}>Open</button>
    </>
  }
  const view = render(<MemoryRouter initialEntries={['/']}><ThemeProvider><AuthProvider>
    <Probe /><App />
  </AuthProvider></ThemeProvider></MemoryRouter>)
  function inspect() {
    fireEvent.click(screen.getByText('Inspect'))
    return { auth, location }
  }
  const { client, signIn } = inspect().auth
  client.defaults.adapter = async config => config.url === '/auth/login'
    ? response(config, token(role)) : requests(config)
  await act(() => signIn({}))
  fireEvent.click(screen.getByText('Open'))
  return { ...view, requests, inspect, client }
}

test('authenticated marketplace uses Gateway parameters and renders only operational records', async () => {
  const { requests, client } = await start('/vehicles' + dates + '&q=QA&size=6&maxPrice=2000&vehicleType=Utility&unknown=1',
    config => response(config, { ...page, items: [car, { ...car, vehicleName: 'Retired', availabilityStatus: 'RETIRED' }] }))
  expect(await screen.findByText(car.vehicleName)).toBeVisible()
  const [config] = requests.mock.calls[0]
  expect(client.getUri(config).split('?')[0]).toBe('http://localhost:8540/api/vehicles')
  expect(config.headers.has('Authorization')).toBe(true)
  expect(config.params).toEqual({ availabilityStatus: 'AVAILABLE', pickupDate: '2099-03-01', returnDate: '2099-03-04',
    q: 'QA', size: '6', page: 0, vehicleType: 'Utility', maxPrice: '2000' })
  expect(screen.queryByText('Retired')).toBeNull()
  expect(screen.getByText('Availability unknown')).toBeVisible()
  expect(document.querySelector('article svg')).toHaveAttribute('aria-hidden', 'true')
  expect(screen.getByRole('link', { name: /View Details/ })).toHaveAttribute('href', detail + dates)
})

test('filters submit deliberately, reset paging, restore history and clear', async () => {
  const { requests, inspect } = await start('/vehicles?page=1', config =>
    response(config, { ...page, total: 13, page: Number(config.params.page) }))
  await screen.findByText('Page 2 of 3')
  change('q', 'QA 123')
  change('vehicleType', 'Multi-purpose')
  change('maxPrice', '2100.50')
  expect(requests).toHaveBeenCalledOnce()
  fireEvent.click(button('Find Vehicles'))
  await screen.findByText('Page 1 of 3')
  expect(requests.mock.lastCall[0].params).toMatchObject({ q: 'QA 123', vehicleType: 'Multi-purpose', maxPrice: '2100.50', page: 0 })
  fireEvent.click(button('Next'))
  await screen.findByText('Page 2 of 3')
  expect(inspect().location.search).toContain('page=1')
  fireEvent.click(button('Back'))
  await screen.findByText('Page 1 of 3')
  fireEvent.click(button('Forward'))
  await screen.findByText('Page 2 of 3')
  fireEvent.click(button('Previous'))
  await screen.findByText('Page 1 of 3')
  fireEvent.click(button('Clear filters'))
  await screen.findByText(car.vehicleName)
  expect(inspect().location.search).toBe('')
  expect(requests.mock.lastCall[0].params).toEqual({ availabilityStatus: 'AVAILABLE', page: 0, size: 6 })
})

test.each(['-1', '0', '1.111', '100000000'])('invalid daily ceiling %s does not dispatch', async value => {
  const { requests } = await start('/vehicles', config => response(config, page))
  await screen.findByText(car.vehicleName)
  change('maxPrice', value)
  fireEvent.click(button('Find Vehicles'))
  expect(screen.getByText(/positive amount/)).toBeVisible()
  expect(requests).toHaveBeenCalledOnce()
})

test.each(['/vehicles?pickupDate=2099-01-01', detail + '?returnDate=2099-04-01', '/vehicles' + dates + '&pickupDate=2099-02-01'])(
  'invalid URL dates prevent reads at %s', async path => {
    const { requests } = await start(path)
    expect(screen.getByText(/Select a valid pickup/)).toBeVisible()
    expect(requests).not.toHaveBeenCalled()
  },
)

test('empty inventory, filtered absence and lost last page are recoverable', async () => {
  await start('/vehicles?page=3', config => response(config, { ...page, items: [], total: 0, page: Number(config.params.page) }))
  fireEvent.click(await screen.findByText('First page'))
  await screen.findByText(/No matching/)
  fireEvent.click(button('Clear filters'))
  await screen.findByText(/No vehicles are currently/)
})

test('a delayed prior response cannot replace the current results', async () => {
  let finish
  const { requests } = await start('/vehicles', config => config.params.q ? response(config, page)
    : new Promise(resolve => { finish = () => resolve(response(config, { ...page, items: [] })) }))
  await waitFor(() => expect(finish).toBeDefined())
  expect(screen.getByText(/Loading vehicle/)).toBeVisible()
  expect(screen.queryByText(car.vehicleName)).toBeNull()
  change('q', 'Touring')
  fireEvent.click(button('Find Vehicles'))
  await screen.findByText(car.vehicleName)
  expect(requests.mock.calls[0][0].signal.aborted).toBe(true)
  await act(async () => finish())
  expect(screen.getByText(car.vehicleName)).toBeVisible()
})

test('details verify dates before allowing the existing booking route, without a mutation', async () => {
  const { inspect, requests } = await start(detail, config => response(config, { ...car, available: true }))
  await screen.findByText(car.registrationNumber)
  expect(button('Continue to Booking')).toBeDisabled()
  change('pickupDate', '2099-03-01')
  fireEvent.click(button('Check availability'))
  expect(requests).toHaveBeenCalledOnce()
  change('returnDate', '2099-03-04')
  fireEvent.click(button('Check availability'))
  await screen.findByText('₹3,121.05')
  expect(requests.mock.lastCall[0].params).toEqual({ pickupDate: '2099-03-01', returnDate: '2099-03-04' })
  change('returnDate', '2099-03-05')
  expect(button('Continue to Booking')).toBeDisabled()
  expect(screen.queryByText('₹3,121.05')).toBeNull()
  fireEvent.click(button('Check availability'))
  await screen.findByText('4 days')
  fireEvent.click(button('Continue to Booking'))
  expect(inspect().location).toMatchObject({ pathname: '/booking/' + car.vehicleId, search: dates.replace('04', '05') })
  expect(requests.mock.calls.every(([config]) => config.method === 'get' && config.url === detail)).toBe(true)
})

test.each([['AVAILABLE', false], ['AVAILABLE', undefined], ['RETIRED', true], ['MAINTENANCE', true]])(
  'blocks booking for %s with availability %s', async (availabilityStatus, available) => {
    await start(detail + dates, config => response(config, { ...car, availabilityStatus, available }))
    await screen.findByText(car.registrationNumber)
    expect(button('Continue to Booking')).toBeDisabled()
  },
)

test.each([['/vehicles', 503], [detail + dates, 503], ['/vehicles', 403]])('read failure and retry at %s (%i)', async (path, code) => {
  let failed = false
  const { inspect } = await start(path, config => {
    if (!failed) {
      failed = true
      throw rejection(config, code, { detail: 'untrusted server detail' })
    }
    return response(config, path === '/vehicles' ? page : car)
  })
  expect(await screen.findByRole('alert')).not.toHaveTextContent('untrusted server detail')
  expect(inspect().auth.authenticated).toBe(true)
  if (code === 503) {
    fireEvent.click(button('Retry'))
    await screen.findByText(car.vehicleName)
  }
})

test('unknown ID shows not found and malformed IDs never dispatch', async () => {
  const { client, requests } = await start(detail, config => { throw rejection(config, 404) })
  expect(await screen.findByRole('alert')).toHaveTextContent('Vehicle not found')
  await expect(getVehicle(client, '../admin')).rejects.toThrow()
  await expect(getVehicle(client, '0')).rejects.toThrow()
  await expect(getVehicle(client, '9223372036854775808')).rejects.toThrow()
  expect(requests).toHaveBeenCalledOnce()
})

test.each(['STAFF', 'ADMIN'])('%s cannot issue a customer marketplace read', async role => {
  const { requests } = await start('/vehicles', undefined, role)
  await screen.findByText('Access denied')
  expect(requests).not.toHaveBeenCalled()
})

test('sign-out aborts pending detail request', async () => {
  const { requests, inspect } = await start(detail, () => new Promise(() => {}))
  await waitFor(() => expect(requests).toHaveBeenCalledOnce())
  act(() => inspect().auth.signOut())
  expect(requests.mock.lastCall[0].signal.aborted).toBe(true)
  expect(screen.queryByText(car.vehicleName)).toBeNull()
})

test('date-only duration and exact paise calculations', () => {
  expect(duration('2104-02-28', '2104-03-01')).toBe(2)
  expect(duration('2100-02-29', '2100-03-01')).toBe(0)
  expect(duration('2099-03-01', '2099-03-01')).toBe(0)
  expect(inr('0.10', 3)).toBe('₹0.30')
  expect(inr('99999999.99', 1000000)).toBe('₹9,99,99,99,99,90,000')
})

test('network failure shows safe recovery without losing authentication', async () => {
  const { inspect } = await start('/vehicles', () => { throw Object.assign(new Error(), { code: 'ERR_NETWORK' }) })
  expect(await screen.findByRole('alert')).toHaveTextContent('Network unavailable')
  expect(button('Retry')).toBeEnabled()
  expect(inspect().auth.authenticated).toBe(true)
})

test('mismatched detail identity cannot enable booking', async () => {
  await start(detail + dates, config => response(config, { ...car, vehicleId: '42', available: true }))
  expect(await screen.findByRole('alert')).toHaveTextContent('could not verify')
  expect(screen.queryByText('Continue to Booking')).toBeNull()
})

test('a protected 401 clears the workspace', async () => {
  const { inspect } = await start('/vehicles', config => { throw rejection(config, 401) })
  await screen.findByText('Session expired')
  expect(inspect().auth.authenticated).toBe(false)
  expect(inspect().location.pathname).toBe('/login')
})
