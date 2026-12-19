// Synthetic response for frontend adapters only. No server signature.
export function token(role = 'CUSTOMER', seconds = 900) {
  const exp = Math.floor(Date.now() / 1000) + seconds
  const payload = btoa(JSON.stringify({ sub: '42', role, exp })).replaceAll('=', '')
  return { accessToken: 'test.' + payload + '.fixture', role, userId: '42', tokenType: 'Bearer', expiresIn: seconds }
}

export function response(config, data, status = 200, headers = {}) {
  return { config, data, status, headers }
}

export function rejection(config, status, data, headers) {
  return { config, response: response(config, data, status, headers) }
}
