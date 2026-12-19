export async function login(client, { email, password }, signal) {
  const response = await client.post('/auth/login', { email, password }, { signal })
  return response.data
}

export async function register(client, { name, email, phone, password }, key, signal) {
  if (!/^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(key)) {
    throw new Error('A registration UUID is required.')
  }
  const response = await client.post('/auth/register', { name, email, phone, password }, {
    headers: { 'Idempotency-Key': key }, signal,
  })
  return response.data
}
