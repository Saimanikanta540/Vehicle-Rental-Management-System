import { act, render, screen, within, fireEvent, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { MemoryRouter, useLocation, useNavigate } from 'react-router-dom'
import App from '../App'
import AuthProvider from '../context/AuthProvider'
import ThemeProvider from '../context/ThemeProvider'
import { parseSession, useAuth } from '../context/auth'
import { rejection, response, token } from '../test/session'
import { permittedDestination, sections } from './catalog'

function mount(path, restricted = '/') {
  const fixture = {}
  function Probe() {
    const auth = useAuth()
    const location = useLocation()
    const navigate = useNavigate()
    return <><button onClick={() => navigate(restricted)}>Visit restricted page</button>
      <button onClick={() => fixture.auth = { ...auth, location }}>Inspect</button></>
  }
  const view = render(
    <MemoryRouter initialEntries={[path]}>
      <ThemeProvider><AuthProvider><Probe /><App /></AuthProvider></ThemeProvider>
    </MemoryRouter>,
  )
  function inspect() {
    fireEvent.click(screen.getByText('Inspect'))
    return fixture.auth
  }
  const { client, signIn } = inspect()
  async function authenticate(role, seconds) {
    client.defaults.adapter = async config => response(config, token(role, seconds))
    await act(() => signIn({ email: 'test@example.invalid', password: 'synthetic-only' }))
  }
  return { ...view, inspect, authenticate, client, signIn }
}

afterEach(() => {
  vi.useRealTimers()
  localStorage.clear()
})

test.each([['/', 'Your journey. Your choice.'], ['/login', 'Welcome back'], ['/register', 'Create your account'],
  ['/unlisted', 'Page not found']])('public navigation to %s', (path, title) => {
  const { inspect } = mount(path)
  expect(inspect().authenticated).toBe(false)
  expect(screen.getByRole('heading', { name: title })).toBeVisible()
  expect(document.title).toContain(title)
  expect(screen.queryByRole('combobox')).toBeNull()
})

test.each([
  ['CUSTOMER', '/my-bookings/91/invoice', 'Invoice', 'My Bookings'],
  ['ADMIN', '/admin/vehicles/82/edit', 'Edit Vehicle', 'Vehicles'],
  ['STAFF', '/staff/rentals/23/return', 'Return Details', 'Active Rentals'],
])('%s restores a nested route and highlights the parent', async (role, path, title, parent) => {
  const { inspect, authenticate } = mount(path)
  expect(inspect().location.pathname).toBe('/login')
  await authenticate(role)
  expect(inspect().location.pathname).toBe(path)
  expect(screen.getByRole('heading', { name: title })).toBeVisible()
  expect(screen.getByRole('link', { name: parent })).toHaveAttribute('aria-current', 'page')
  expect(screen.getByRole('main')).toHaveFocus()
})

test.each(['CUSTOMER', 'ADMIN', 'STAFF'])('%s can open shared notifications', async role => {
  const { authenticate } = mount('/notifications')
  await authenticate(role)
  expect(screen.getByRole('heading', { name: 'Notifications' })).toBeVisible()
})

test.each([
  ['CUSTOMER', '/admin'], ['CUSTOMER', '/staff'], ['STAFF', '/my-bookings/2/feedback'],
  ['STAFF', '/admin/users'], ['ADMIN', '/staff'], ['ADMIN', '/profile'],
])('%s cannot enter %s and stays signed in', async (role, path) => {
  const { authenticate, inspect } = mount('/login', path)
  await authenticate(role)
  // A same-session browser history entry must still pass the guard.
  fireEvent.click(screen.getByText('Visit restricted page'))
  expect(inspect().location.pathname).toBe('/forbidden')
  expect(inspect().authenticated).toBe(true)
  expect(screen.getByText('Access denied')).toBeVisible()
})

test.each(['//outside.test', 'https://outside.test', '/login', '/admin', '/vehicles/..', '/my-bookings/%2f', '/dev/showcase'])(
  'rejects unsafe or incompatible return path %s', path => {
    expect(permittedDestination(path, 'CUSTOMER')).toBeNull()
  },
)

test('incompatible destination falls back to the permitted workspace', async () => {
  const { authenticate, inspect } = mount('/admin')
  await authenticate('STAFF')
  expect(inspect().location.pathname).toBe('/staff')
})

test('navigation and sign-out clear access and abort pending work while retaining theme', async () => {
  const { authenticate, client, inspect } = mount('/login')
  await authenticate('CUSTOMER')
  fireEvent.click(screen.getByRole('link', { name: 'My Bookings' }))
  expect(inspect().location.pathname).toBe('/my-bookings')
  fireEvent.click(screen.getByLabelText('Switch to dark theme'))
  let signal
  client.defaults.adapter = config => new Promise(resolve => {
    signal = config.signal
    signal.addEventListener('abort', () => resolve(response(config, {})))
  })
  const pending = client.get('/vehicles').catch(error => error)
  await waitFor(() => expect(signal).toBeDefined())
  fireEvent.click(within(screen.getByRole('banner')).getByRole('button', { name: 'Sign Out' }))
  expect((await pending).cancelled).toBe(true)
  expect(inspect().authenticated).toBe(false)
  expect(inspect().location.pathname).toBe('/')
  expect(localStorage.getItem('motor-theme')).toBe('dark')
})

test('remount loses the session without persistent token storage', async () => {
  const first = mount('/vehicles')
  await first.authenticate('CUSTOMER')
  expect(first.inspect().userId).toBe('42')
  expect(localStorage.length).toBe(0)
  expect(sessionStorage.length).toBe(0)
  expect(document.cookie).toBe('')
  expect(first.inspect().location.state).toBeNull()
  first.unmount()
  expect(mount('/vehicles').inspect().location.pathname).toBe('/login')
})

test('timer expires the matching session only and unmount cleans up', async () => {
  vi.useFakeTimers()
  const { authenticate, inspect, unmount } = mount('/vehicles')
  await authenticate('CUSTOMER', 5)
  await authenticate('CUSTOMER', 20)
  act(() => vi.advanceTimersByTime(6000))
  expect(inspect().authenticated).toBe(true)
  act(() => vi.advanceTimersByTime(15000))
  expect(screen.getByText('Session expired')).toBeVisible()
  expect(inspect().location.pathname).toBe('/login')
  await authenticate('CUSTOMER')
  const count = vi.getTimerCount()
  unmount()
  expect(vi.getTimerCount()).toBeLessThan(count)
})

test.each(['focus', 'visibilitychange'])('rechecks expiry on %s', async event => {
  vi.useFakeTimers()
  const { authenticate, inspect } = mount('/vehicles')
  await authenticate('CUSTOMER')
  vi.setSystemTime(Date.now() + 901000)
  fireEvent(event === 'focus' ? window : document, new Event(event))
  expect(inspect().status).toBe('expired')
})

test('late login cannot replace a newer session', async () => {
  const { authenticate, signIn, client, inspect } = mount('/login')
  let finish
  client.defaults.adapter = config => new Promise(resolve => {
    finish = () => resolve(response(config, token('CUSTOMER')))
  })
  const old = signIn({}).catch(error => error)
  await waitFor(() => expect(finish).toBeDefined())
  await authenticate('ADMIN')
  finish()
  expect((await old).cancelled).toBe(true)
  expect(inspect().role).toBe('ADMIN')
})

test('protected 401 invalidates the matching session', async () => {
  const { authenticate, client, inspect } = mount('/vehicles')
  await authenticate('CUSTOMER')
  client.defaults.adapter = async config => { throw rejection(config, 401) }
  await act(async () => { await expect(client.get('/vehicles')).rejects.toMatchObject({ status: 401 }) })
  expect(inspect().status).toBe('expired')
  expect(screen.getByText('Session expired')).toBeVisible()
})

test.each(['CUSTOMER', 'ADMIN', 'STAFF'])('%s catalogue requires login and restores each page', async role => {
  for (const [pattern, title] of sections[role]) {
    const path = pattern.replace(/:\w+/, '42')
    const { inspect, authenticate, unmount } = mount(path)
    expect(inspect().location.pathname).toBe('/login')
    await authenticate(role)
    expect(inspect().location.pathname).toBe(path)
    expect(document.title).toBe(title + ' | MOTOR')
    unmount()
  }
})

test('session uses the earlier expiry and rejects conflicting identity claims', () => {
  vi.useFakeTimers()
  vi.setSystemTime(1800000000000)
  expect(parseSession({ ...token('CUSTOMER', 5), expiresIn: 900 }).expiresAt).toBe(Date.now() + 5000)
  expect(parseSession({ ...token(), expiresIn: 10 }).expiresAt).toBe(Date.now() + 10000)
  expect(() => parseSession({ ...token(), userId: '43' })).toThrow()
  expect(() => parseSession({ ...token(), role: 'STAFF' })).toThrow()
})

test('invalid responses and unsupported roles fail closed', () => {
  for (const data of [null, {}, token('UNKNOWN'), token('STAFF', -1),
    { ...token(), tokenType: 'Basic' }, { ...token(), userId: 42 }, { ...token(), accessToken: 'broken' }]) {
    expect(() => parseSession(data)).toThrow()
  }
})

test('only a valid pathname is retained across the login redirect', () => {
  const { inspect } = mount('/vehicles/81?filter=test#results')
  expect(inspect().location.state).toEqual({ from: '/vehicles/81' })
})

test('malformed route IDs never become intended destinations', () => {
  mount('/vehicles/invalid')
  expect(screen.getByRole('heading')).toHaveTextContent('Page not found')
})

test('a forbidden API response keeps the signed-in workspace', async () => {
  const { authenticate, client, inspect } = mount('/staff')
  await authenticate('STAFF')
  client.defaults.adapter = async config => { throw rejection(config, 403) }
  await expect(client.get('/users/42')).rejects.toMatchObject({ status: 403 })
  expect(inspect().role).toBe('STAFF')
  expect(inspect().location.pathname).toBe('/staff')
})
