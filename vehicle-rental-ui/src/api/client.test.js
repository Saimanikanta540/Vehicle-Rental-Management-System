import axios from 'axios'
import { expect, test, vi } from 'vitest'
import { createClient } from './client'
import { login, register } from './authApi'
import { rejection, response, token } from '../test/session'

function setup() {
  const session = { ...token(), expiresAt: Date.now() + 900000, signal: new AbortController().signal }
  const invalidate = vi.fn()
  const client = createClient(() => session, invalidate)
  const adapter = vi.fn(async config => response(config, {}, 200, { etag: '"2"' }))
  client.defaults.adapter = adapter
  return { client, session, invalidate, adapter }
}

test('uses Gateway and attaches only the session and operation headers requested', async () => {
  const { client, session } = setup()
  const { config, headers } = await client.get('/vehicles/1')
  expect(client.getUri(config)).toBe('http://localhost:8540/api/vehicles/1')
  expect(config.headers.get('Authorization')).toBe('Bearer ' + session.accessToken)
  expect(config.headers.has('Idempotency-Key')).toBe(false)
  expect(headers.get('etag')).toBe('"2"')
  const result = await client.delete('/vehicles/1', { headers: { 'If-Match': '"2"' } })
  expect(result.config.headers.get('If-Match')).toBe('"2"')
})

test.each(['https://outside.test', '//outside.test', '/internal/accounts', '/vehicles/../internal', '/auth/accounts'])(
  'blocks non-resource path %s before dispatch', async path => {
    const { client, adapter } = setup()
    await expect(client.get(path)).rejects.toMatchObject({ kind: 'request' })
    expect(adapter).not.toHaveBeenCalled()
  },
)

test('blocks overriding the Gateway', async () => {
  const { client, adapter } = setup()
  await expect(client.get('/vehicles', { baseURL: 'https://outside.test' })).rejects.toThrow()
  expect(adapter).not.toHaveBeenCalled()
})

test('expired and anonymous sessions cannot dispatch protected operations', async () => {
  const { client, session, adapter, invalidate } = setup()
  session.expiresAt = Date.now()
  await expect(client.get('/vehicles')).rejects.toMatchObject({ cancelled: true })
  expect(invalidate).toHaveBeenCalledWith(session.signal)
  const anonymous = createClient(() => null, invalidate)
  await expect(anonymous.get('/vehicles', { adapter })).rejects.toMatchObject({ cancelled: true })
  expect(adapter).not.toHaveBeenCalled()
})

test('login 401 does not inherit a token or invalidate a current session', async () => {
  const { client, adapter, invalidate } = setup()
  client.defaults.headers.common.Authorization = 'inherited'
  client.defaults.headers.common['X-Profile-Key'] = 'inherited'
  adapter.mockImplementation(async config => { throw rejection(config, 401, { detail: 'Invalid credentials' }) })
  await expect(login(client, { email: 'user@example.invalid', password: 'fixture' }))
    .rejects.toMatchObject({ status: 401, message: 'Invalid credentials' })
  const [request] = adapter.mock.calls[0]
  expect(request.headers.has('Authorization')).toBe(false)
  expect(request.url).toBe('/auth/login')
  expect(request.headers.has('X-Profile-Key')).toBe(false)
  expect(request.timeout).toBe(15000)
  expect(invalidate).not.toHaveBeenCalled()
})

test.each(['PENDING', 'CREATED'])('explicit registration key and %s profile survive replay', async profileStatus => {
  const { client, adapter } = setup()
  const key = crypto.randomUUID()
  const body = { name: 'Test', email: 'user@example.invalid', phone: '1234567890', password: 'fixture' }
  adapter.mockImplementation(async config => response(config, { userId: '42', profileStatus }, 201))
  await expect(register(client, body)).rejects.toThrow()
  for (let i = 0; i < 2; i++) {
    expect(await register(client, { ...body, role: 'ADMIN' }, key)).toEqual({ userId: '42', profileStatus })
  }
  expect(adapter).toHaveBeenCalledTimes(2)
  for (const [config] of adapter.mock.calls) {
    expect(config.url).toBe('/auth/register')
    expect(JSON.parse(config.data)).toEqual(body)
    expect(config.headers.get('Idempotency-Key')).toBe(key)
    expect(config.headers.has('Authorization')).toBe(false)
  }
})

test.each([400, 403, 404, 409, 412, 422, 429, 500, 503])('preserves HTTP %i and never retries', async status => {
  const { client, adapter, invalidate } = setup()
  const data = { detail: 'Backend detail', code: 'TEST', correlationId: 'example', fieldErrors: [{ field: 'name' }] }
  adapter.mockImplementation(async config => { throw rejection(config, status, data, { 'retry-after': '60' }) })
  const error = await client.put('/vehicles/1', {}).catch(error => error)
  expect(error).toMatchObject({ status, code: data.code, fieldErrors: data.fieldErrors, correlationId: 'example', retryAfter: '60' })
  expect(error.message === data.detail).toBe(status < 500)
  expect(error.config).toBeUndefined()
  expect(adapter).toHaveBeenCalledOnce()
  expect(invalidate).not.toHaveBeenCalled()
})

test.each([['ERR_NETWORK', 'network'], ['ECONNABORTED', 'timeout'], ['ETIMEDOUT', 'timeout']])(
  'distinguishes %s and never repeats a payment', async (code, kind) => {
    const { client, adapter } = setup()
    adapter.mockRejectedValue(new axios.AxiosError('Failure', code))
    await expect(client.post('/payments', {})).rejects.toMatchObject({ kind, cancelled: false })
    expect(adapter).toHaveBeenCalledOnce()
  },
)

test('caller cancellation is distinct from network failure', async () => {
  const { client, adapter } = setup()
  const controller = new AbortController()
  controller.abort()
  await expect(client.get('/vehicles', { signal: controller.signal })).rejects.toMatchObject({ kind: 'cancelled', cancelled: true })
  expect(adapter).not.toHaveBeenCalled()
})

test('session cancellation discards a late success even with a caller signal', async () => {
  const { client, session, adapter } = setup()
  const controller = new AbortController()
  session.signal = controller.signal
  adapter.mockImplementation(async config => {
    controller.abort()
    return response(config, { private: true })
  })
  await expect(client.get('/users/42', { signal: new AbortController().signal }))
    .rejects.toMatchObject({ kind: 'cancelled', cancelled: true })
  expect(adapter).toHaveBeenCalledOnce()
})

test('a stale 401 cannot clear a newer session', async () => {
  const { client, adapter, session, invalidate } = setup()
  adapter.mockImplementation(async config => {
    session.signal = new AbortController().signal
    throw rejection(config, 401)
  })
  await expect(client.get('/vehicles')).rejects.toMatchObject({ status: 401 })
  expect(invalidate).not.toHaveBeenCalled()
})
