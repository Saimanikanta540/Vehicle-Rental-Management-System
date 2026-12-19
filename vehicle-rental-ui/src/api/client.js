import axios from 'axios'

const gateway = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8540/api').replace(/\/$/, '')

const messages = {
  400: 'Check your request.',
  401: 'Authentication required.',
  403: 'Access denied.',
  404: 'Resource not found.',
  409: 'The request conflicts with the current state.',
  412: 'Reload the latest version.',
  422: 'Check the submitted values.',
  429: 'Too many requests. Try again later.',
  500: 'The service could not complete the request.',
  503: 'Service temporarily unavailable.',
}

function normalize(error) {
  const { status, data, headers } = error.response ?? {}
  const cancelled = axios.isCancel(error)
  const timeout = ['ECONNABORTED', 'ETIMEDOUT'].includes(error.code)
  const kind = cancelled ? 'cancelled' : timeout ? 'timeout' : status ? 'http'
    : error.code === 'ERR_NETWORK' ? 'network' : 'request'
  const fallback = {
    cancelled: 'Request cancelled.', timeout: 'Request timed out.',
    network: 'Network unavailable.', request: 'Request blocked.',
  }
  const detail = data?.detail ?? data?.message
  const message = status && status < 500 && typeof detail === 'string'
    ? detail : messages[status] ?? fallback[kind] ?? 'Service error.'

  // Do not propagate Axios config, authorization headers or submitted credentials.
  return Object.assign(new Error(message), {
    kind, status, cancelled, code: data?.code, fieldErrors: data?.fieldErrors,
    correlationId: data?.correlationId, retryAfter: headers?.['retry-after'],
  })
}

export function createClient(getSession, invalidate) {
  const client = axios.create({ baseURL: gateway, timeout: 15000, headers: { Accept: 'application/json' } })

  client.interceptors.request.use(config => {
    const path = config.url
    const publicAuth = config.method === 'post' && ['/auth/login', '/auth/register'].includes(path)
    // Only resource paths are accepted. Query parameters belong in config.params.
    const resource = /^\/(users|vehicles|bookings|notifications|payments)(\/[a-zA-Z0-9-]+)*$/
    if (!/^https?:\/\/localhost:8540\/api$/.test(gateway) || config.baseURL !== gateway ||
      config.auth || typeof path !== 'string' || (!publicAuth && !resource.test(path))) {
      throw new Error('Invalid Gateway request')
    }
    config.headers.delete('Authorization')
    config.headers.delete('X-Profile-Key')
    if (publicAuth) return config

    const session = getSession()
    if (!session || session.expiresAt <= Date.now()) {
      if (session) invalidate(session.signal)
      throw new axios.CanceledError('No active session')
    }
    config.sessionSignal = session.signal
    config.signal = config.signal ? AbortSignal.any([config.signal, session.signal]) : session.signal
    config.headers.set('Authorization', 'Bearer ' + session.accessToken)
    return config
  })

  client.interceptors.response.use(response => response, error => {
    const signal = error.config?.sessionSignal
    if (error.response?.status === 401 && signal && signal === getSession()?.signal) {
      invalidate(signal)
    }
    throw normalize(error)
  })
  return client
}
