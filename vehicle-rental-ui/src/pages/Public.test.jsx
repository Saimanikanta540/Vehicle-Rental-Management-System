import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { expect, test, vi } from 'vitest'
import App from '../App'
import AuthProvider from '../context/AuthProvider'
import { useAuth } from '../context/auth'
import ThemeProvider from '../context/ThemeProvider'
import { rejection, response, token } from '../test/session'
import { safeSearch } from '../routes/search'

function mount(path, adapter = vi.fn()) {
  const state = {}
  function Probe() {
    const auth = useAuth()
    const location = useLocation()
    return <button onClick={() => Object.assign(state, { auth, location })}>Inspect</button>
  }
  render(<MemoryRouter initialEntries={[path]}>
    <ThemeProvider><AuthProvider><Probe /><App /></AuthProvider></ThemeProvider>
  </MemoryRouter>)
  function inspect() {
    fireEvent.click(screen.getByText('Inspect'))
    return state
  }
  inspect().auth.client.defaults.adapter = adapter
  return inspect
}

const field = name => document.querySelector('input[name="' + name + '"]')
function fill(values) {
  for (const [name, value] of Object.entries(values)) fireEvent.change(field(name), { target: { value } })
}
function submit() {
  fireEvent.submit(document.querySelector('form'))
}
const password = '  example only  '
const credentials = { email: 'Example@example.invalid', password }
const customer = { ...credentials, name: 'Test Customer', phone: '1234567890', confirm: password }
const dates = { pickupDate: '2099-03-01', returnDate: '2099-03-05', vehicleType: 'SUV' }
const query = '?' + new URLSearchParams(dates)

test('public landing rejects missing, past and reversed dates without inventory access', () => {
  const adapter = vi.fn()
  const inspect = mount('/', adapter)
  submit()
  expect(field('pickupDate')).toHaveFocus()
  fill({ ...dates, pickupDate: '2000-01-01' })
  submit()
  expect(screen.getByText(/today or later/)).toBeVisible()
  fill({ ...dates, returnDate: dates.pickupDate })
  submit()
  expect(field('returnDate')).toHaveFocus()
  expect(inspect().location.pathname).toBe('/')
  expect(adapter).not.toHaveBeenCalled()
})

test('search survives registration and customer login without copying passwords', async () => {
  const inspect = mount('/', async config => response(config, config.url === '/auth/register'
    ? { userId: '42', profileStatus: 'CREATED' } : token()))
  fill(dates)
  submit()
  expect(inspect().location.state).toEqual({ from: '/vehicles', search: query })
  fireEvent.click(screen.getByText('Create customer account'))
  fill(customer)
  submit()
  fireEvent.click(await screen.findByText('Sign In'))
  expect(field('password')).toHaveValue('')
  expect(inspect().location.state).toEqual({ from: '/vehicles', search: query })
  fill(credentials)
  submit()
  await screen.findByRole('heading', { name: 'Available vehicles' })
  expect(inspect().location).toMatchObject({ pathname: '/vehicles', search: query, state: null })
})

test('signed-in customer can search from home without another login', async () => {
  const adapter = vi.fn(async config => response(config, token()))
  const inspect = mount('/', adapter)
  await act(() => inspect().auth.signIn(credentials))
  fill(dates)
  submit()
  expect(inspect().location).toMatchObject({ pathname: '/vehicles', search: query })
  await waitFor(() => expect(adapter.mock.calls.map(([config]) => config.url)).toEqual(['/auth/login', '/vehicles']))
})

test.each(['pickupDate=2099-02-29&returnDate=2099-03-01', 'pickupDate=2099-03-01',
  'returnDate=2099-03-01&pickupDate=2099-03-02', 'page=-1&size=101&maxPrice=0',
  'page=21474836&size=0&maxPrice=1.234', 'redirect=//example.invalid&token=example&q=https://example.invalid',
  'vehicleType=a&vehicleType=b&q=Bearer+example', { search: '/admin' }])('drops unsafe search %j', search => {
  expect(safeSearch(search)).toBe('')
})

test('keeps only supported filters in range', () => {
  expect(safeSearch('?q=City&maxPrice=2000.50&page=0&size=100&password=secret')).toBe('?q=City&maxPrice=2000.50&page=0&size=100')
})

test('login validates required fields and allows password visibility', () => {
  mount('/login')
  submit()
  expect(field('email')).toHaveFocus()
  expect(field('password')).toHaveAccessibleDescription('Enter your password.')
  fireEvent.click(screen.getByLabelText('Show password'))
  expect(field('password')).toHaveAttribute('type', 'text')
  fireEvent.click(screen.getByLabelText('Hide password'))
  expect(field('password')).toHaveAttribute('type', 'password')
})

test.each([['CUSTOMER', '/vehicles'], ['ADMIN', '/admin'], ['STAFF', '/staff']])('login routes %s safely', async (role, path) => {
  const adapter = vi.fn(async config => response(config, token(role)))
  const inspect = mount('/vehicles' + query + '&token=bad#ignored', adapter)
  fill(credentials)
  submit()
  await waitFor(() => expect(inspect().location.pathname).toBe(path))
  expect(inspect().location.search).toBe(role === 'CUSTOMER' ? query : '')
  expect(JSON.parse(adapter.mock.calls[0][0].data)).toEqual({ email: credentials.email.toLowerCase(), password })
  expect(localStorage.length + sessionStorage.length).toBe(0)
})

test.each([[401, /incorrect/], [429, /60 seconds/], [503, /unavailable/], [400, /Check your details/]])(
  'login handles %i without leaking server detail or retrying', async (status, pattern) => {
    const adapter = vi.fn(async config => { throw rejection(config, status, { detail: password }, { 'retry-after': '60' }) })
    mount('/login', adapter)
    fill({ ...credentials, password: 'short' })
    submit()
    expect(await screen.findByRole('alert')).toHaveTextContent(pattern)
    expect(adapter).toHaveBeenCalledOnce()
  },
)

test('pending login blocks resubmission and aborts when leaving the form', async () => {
  let finish
  const adapter = vi.fn(config => new Promise(resolve => { finish = () => resolve(response(config, token())) }))
  const inspect = mount('/login', adapter)
  fill(credentials)
  submit()
  submit()
  await waitFor(() => expect(adapter).toHaveBeenCalledOnce())
  expect(screen.getByText('Sign In')).toBeDisabled()
  fireEvent.click(screen.getByText('Create customer account'))
  expect(adapter.mock.calls[0][0].signal.aborted).toBe(true)
  await act(async () => finish())
  expect(inspect().auth.authenticated).toBe(false)
})

test.each([['email', 'bad'], ['name', ' '.repeat(5)], ['name', 'A'.repeat(101)], ['phone', '123-4567'],
  ['password', '😀'.repeat(11)], ['password', '😀'.repeat(19)], ['confirm', 'different']])(
  'registration focuses invalid %s', (name, value) => {
    const adapter = vi.fn()
    mount('/register', adapter)
    fill({ ...customer, [name]: value })
    submit()
    expect(field(name)).toHaveFocus()
    expect(field(name)).toHaveAttribute('aria-invalid', 'true')
    expect(adapter).not.toHaveBeenCalled()
  },
)

test.each(['PENDING', 'CREATED'])('registration %s submits only customer fields once and stays signed out', async profileStatus => {
  let finish
  const adapter = vi.fn(config => new Promise(resolve => {
    finish = () => resolve(response(config, { userId: '42', profileStatus }, 201))
  }))
  const inspect = mount('/register', adapter)
  submit()
  expect(field('name')).toHaveFocus()
  fill(customer)
  submit()
  submit()
  await waitFor(() => expect(adapter).toHaveBeenCalledOnce())
  expect(screen.getByText('Create Account')).toBeDisabled()
  const [config] = adapter.mock.calls[0]
  expect(config.headers.get('Idempotency-Key')).toMatch(/^[a-f0-9-]{36}$/)
  expect(JSON.parse(config.data)).toEqual({ email: credentials.email.toLowerCase(), password, name: customer.name, phone: customer.phone })
  await act(async () => finish())
  expect(screen.getByText('Account created')).toHaveFocus()
  expect(screen.getByRole('status')).toHaveTextContent(profileStatus === 'PENDING' ? /in progress/ : /profile is ready/)
  expect(inspect().auth.authenticated).toBe(false)
  expect(localStorage.length + sessionStorage.length).toBe(0)
})

test('registration reuses the UUID after uncertainty and rotates it on edit or conflict', async () => {
  const adapter = vi.fn()
  for (const status of [503, 503, 409, 409]) adapter.mockImplementationOnce(async config => { throw rejection(config, status) })
  mount('/register', adapter)
  fill(customer)
  submit()
  await screen.findByText('Retry registration')
  submit()
  await screen.findByRole('alert')
  fill({ name: 'Edited Customer' })
  submit()
  await screen.findByText(/already in use/)
  submit()
  await screen.findByText(/already in use/)
  const keys = adapter.mock.calls.map(([config]) => config.headers.get('Idempotency-Key'))
  expect(keys).toHaveLength(4)
  expect(keys[0]).toBe(keys[1])
  expect(keys[2]).not.toBe(keys[1])
  expect(keys[3]).not.toBe(keys[2])
})

test.each(['ERR_NETWORK', 'ECONNABORTED'])('registration %s waits for manual replay with identical body and UUID', async code => {
  const adapter = vi.fn().mockRejectedValueOnce({ code })
    .mockImplementationOnce(async config => response(config, { userId: '42', profileStatus: 'CREATED' }, 201))
  mount('/register', adapter)
  fill({ ...customer, password: '😀'.repeat(18), confirm: '😀'.repeat(18) })
  submit()
  const retry = await screen.findByText('Retry registration')
  expect(adapter).toHaveBeenCalledOnce()
  fireEvent.click(retry)
  await screen.findByText('Account created')
  const [[a], [b]] = adapter.mock.calls
  expect(b.data).toBe(a.data)
  expect(b.headers.get('Idempotency-Key')).toBe(a.headers.get('Idempotency-Key'))
})
