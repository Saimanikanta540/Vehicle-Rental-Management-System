import { useEffect, useState } from 'react'
import { createClient } from '../api/client'
import { login } from '../api/authApi'
import { AuthContext, parseSession } from './auth'

function createSessionManager(setState) {
  let current = null
  let pending = null

  function endSession(signal) {
    if (signal && current?.signal !== signal) return
    if (!signal) {
      pending?.abort()
      pending = null
    }
    current?.controller.abort()
    current = null
    setState({ status: signal ? 'expired' : 'anonymous' })
  }

  const client = createClient(() => current, endSession)

  async function signIn(credentials, signal) {
    pending?.abort()
    const attempt = new AbortController()
    pending = attempt
    try {
      const active = signal ? AbortSignal.any([signal, attempt.signal]) : attempt.signal
      const data = await login(client, credentials, active)
      active.throwIfAborted()
      const session = parseSession(data)
      current?.controller.abort()
      const controller = new AbortController()
      current = { ...session, controller, signal: controller.signal }
      setState({ status: 'authenticated', role: session.role, userId: session.userId, expiresAt: session.expiresAt })
    } finally {
      if (pending === attempt) pending = null
    }
  }

  function watchExpiry() {
    const session = current
    if (!session) return
    function check() {
      if (Date.now() >= session.expiresAt) endSession(session.signal)
    }
    const timer = setTimeout(check, Math.max(0, session.expiresAt - Date.now()))
    window.addEventListener('focus', check)
    document.addEventListener('visibilitychange', check)
    return () => {
      clearTimeout(timer)
      window.removeEventListener('focus', check)
      document.removeEventListener('visibilitychange', check)
    }
  }

  function dispose() {
    pending?.abort()
    current?.controller.abort()
    current = null
  }
  return { client, signIn, signOut: () => endSession(), watchExpiry, dispose }
}

export default function AuthProvider({ children }) {
  const [state, setState] = useState({ status: 'anonymous' })
  const [manager] = useState(() => createSessionManager(setState))
  const { client, signIn, signOut } = manager
  useEffect(() => manager.watchExpiry(), [manager, state])
  useEffect(() => manager.dispose, [manager])

  return (
    <AuthContext value={{ ...state, authenticated: state.status === 'authenticated',
      client, signIn, signOut }}>
      {children}
    </AuthContext>
  )
}
