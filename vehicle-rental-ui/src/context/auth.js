import { createContext, useContext } from 'react'

export const AuthContext = createContext(null)

export function useAuth() {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('AuthProvider is required')
  return auth
}

export function parseSession(data) {
  const { accessToken, tokenType, expiresIn, userId, role } = data ?? {}
  const invalid = new Error('Invalid sign-in response.')
  if (typeof accessToken !== 'string' || !/^[\w-]+\.[\w-]+\.[\w-]+$/.test(accessToken)
    || tokenType !== 'Bearer' || !Number.isInteger(expiresIn) || expiresIn <= 0 || expiresIn > 900
    || typeof userId !== 'string' || !/^[1-9]\d*$/.test(userId)
    || !['CUSTOMER', 'ADMIN', 'STAFF'].includes(role)) throw invalid

  // Decoded claims only constrain the UI session. The server verifies signatures.
  let claims
  try {
    const payload = accessToken.split('.')[1].replaceAll('-', '+').replaceAll('_', '/')
    claims = JSON.parse(atob(payload))
  } catch {
    throw invalid
  }
  if (claims?.sub !== userId || claims.role !== role || !Number.isSafeInteger(claims.exp)) throw invalid
  const expiresAt = Math.min(claims.exp * 1000, Date.now() + expiresIn * 1000)
  if (expiresAt <= Date.now()) throw invalid
  return { userId, role, accessToken, expiresAt }
}
