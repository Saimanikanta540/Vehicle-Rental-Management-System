import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { Eye, EyeOff } from 'lucide-react'
import { useAuth } from '../context/auth'
import { register } from '../api/authApi'
import Alert from '../components/ui/Alert'
import InputField from '../components/ui/InputField'
import Button from '../components/ui/Button'

function Password({ label, ...props }) {
  const [visible, setVisible] = useState(false)
  const Icon = visible ? EyeOff : Eye
  return <InputField {...props} label={label} type={visible ? 'text' : 'password'}
    action={<button type="button" aria-label={(visible ? 'Hide ' : 'Show ') + label.toLowerCase()}
      onClick={() => setVisible(!visible)} className="absolute top-0 right-0 grid size-10 place-items-center rounded-md text-secondary-text">
      <Icon size={18} aria-hidden />
    </button>} />
}

function validate(data, registration, form) {
  const errors = {}
  if (registration && (!data.name || data.name.length > 100)) errors.name = 'Enter your name in 100 characters or fewer.'
  if (!data.email || data.email.length > 100 || form.elements.email.validity.typeMismatch) {
    errors.email = 'Enter a valid email address of up to 100 characters.'
  }
  if (registration && !/^[0-9]{7,15}$/.test(data.phone)) errors.phone = 'Enter 7 to 15 digits without spaces.'
  if (!data.password.trim()) errors.password = 'Enter your password.'
  else if (registration) {
    if (Array.from(data.password).length < 12) errors.password = 'Use at least 12 characters.'
    else if (new TextEncoder().encode(data.password).length > 72) errors.password = 'Use at most 72 UTF-8 bytes.'
  }
  if (registration && (!form.elements.confirm.value || form.elements.confirm.value !== data.password)) {
    errors.confirm = 'Enter the same password again.'
  }
  return errors
}

function message(error, registration) {
  const seconds = /^\d+$/.test(error.retryAfter) ? ' Try again in ' + error.retryAfter + ' seconds.' : ' Try again later.'
  if (error.status === 429) return 'Too many attempts.' + seconds
  if (error.status === 401) return 'The email address or password is incorrect.'
  if (error.status === 409) return 'This email or registration key is already in use. Try signing in.'
  if (error.status === 400 || error.status === 422) return 'Check your details and try again.'
  if (registration) return 'We could not confirm account creation. Retry with the same details to check the result.'
    + (/^\d+$/.test(error.retryAfter) ? seconds : '')
  if (error.kind === 'timeout') return 'Sign-in timed out. Please try again.'
  if (error.kind === 'network') return 'Check your connection and try again.'
  return 'Sign-in is temporarily unavailable.' + seconds
}

export default function AccountForm({ registration = false }) {
  const intent = useOutletContext()
  const { client, signIn, status } = useAuth()
  const [errors, setErrors] = useState({})
  const [failure, setFailure] = useState('')
  const [retry, setRetry] = useState(false)
  const [loading, setLoading] = useState(false)
  const [profile, setProfile] = useState('')
  const pending = useRef(null)
  const attempt = useRef(null)
  const success = useRef(null)
  const notice = useRef(null)

  useEffect(() => () => pending.current?.abort(), [])
  useEffect(() => { if (failure) notice.current?.focus() }, [failure])
  useEffect(() => { if (profile) success.current.focus() }, [profile])

  async function submit(event) {
    event.preventDefault()
    if (pending.current) return
    const form = event.currentTarget
    const fields = form.elements
    const data = { email: fields.email.value.trim().toLowerCase(), password: fields.password.value }
    if (registration) {
      data.name = fields.namedItem('name').value.trim()
      data.phone = fields.phone.value.trim()
    }
    const invalid = validate(data, registration, form)
    setErrors(invalid)
    setFailure('')
    const first = Object.keys(invalid)[0]
    if (first) return fields.namedItem(first).focus()

    const controller = new AbortController()
    pending.current = controller
    setLoading(true)
    try {
      if (!registration) {
        await signIn(data, controller.signal)
        return
      }
      const previous = attempt.current
      if (!previous || Object.keys(data).some(key => previous.data[key] !== data[key])) {
        attempt.current = { key: crypto.randomUUID(), data }
      }
      const result = await register(client, data, attempt.current.key, controller.signal)
      if (controller.signal.aborted) return
      if (typeof result?.userId !== 'string' || !/^[1-9]\d*$/.test(result.userId)
        || !['PENDING', 'CREATED'].includes(result.profileStatus)) throw new Error('Unexpected registration response')
      attempt.current = null
      form.reset()
      setProfile(result.profileStatus)
    } catch (error) {
      if (controller.signal.aborted || error.cancelled) return
      if ([400, 401, 403, 409, 422, 429].includes(error.status)) attempt.current = null
      setRetry(!!attempt.current)
      setFailure(message(error, registration))
    } finally {
      pending.current = null
      if (!controller.signal.aborted) setLoading(false)
    }
  }

  if (profile) return <div className="space-y-6">
    <h1 className="headline-lg" ref={success} tabIndex={-1}>Account created</h1>
    <Alert tone="success">{profile === 'CREATED' ? 'Your customer profile is ready.'
      : 'Your account is ready. Profile setup is still in progress. You can sign in now.'}</Alert>
    <Link className="action w-full bg-primary text-on-primary" to="/login" replace state={intent}>Sign In</Link>
  </div>

  return <div className="space-y-6">
    <div className="space-y-2">
      <h1 className="headline-lg">{registration ? 'Create your account' : 'Welcome back'}</h1>
      <p className="body-lg text-secondary-text">{registration ? 'Register as a MOTOR customer to book vehicles and manage your rentals.'
        : 'Sign in with your MOTOR account email and password.'}</p>
    </div>
    {!registration && status === 'expired' && <Alert tone="warning" title="Session expired">Sign in again to continue.</Alert>}
    {failure && <div tabIndex={-1} ref={notice}><Alert tone="error">{failure}</Alert></div>}
    <form method="post" noValidate onSubmit={submit}>
      <fieldset disabled={loading} className={registration ? 'grid min-w-0 gap-4' : 'grid min-w-0 gap-5'}>
        {registration && <InputField label="Full name" name="name" autoComplete="name" required error={errors.name} />}
        <InputField label="Email address" type="email" name="email" required autoComplete={registration ? 'email' : 'username'}
          placeholder="you@example.com" error={errors.email} />
        {registration && <InputField label="Phone number" name="phone" type="tel" inputMode="numeric" autoComplete="tel"
          required error={errors.phone} />}
        <Password label="Password" required name="password" error={errors.password}
          autoComplete={registration ? 'new-password' : 'current-password'}
          helper={registration ? 'At least 12 characters, up to 72 UTF-8 bytes.' : undefined} />
        {registration && <Password label="Confirm password" required name="confirm" autoComplete="new-password" error={errors.confirm} />}
        <Button loading={loading} type="submit">{registration ? failure && retry ? 'Retry registration' : 'Create Account' : 'Sign In'}</Button>
      </fieldset>
      <span className="sr-only" role="status">{loading ? registration ? 'Creating account' : 'Signing in' : ''}</span>
    </form>
    <p className="text-center text-secondary-text">{registration ? 'Already have an account?' : 'New to MOTOR?'}{' '}
      <Link className="label-lg text-primary hover:underline" state={intent} to={registration ? '/login' : '/register'}>
        {registration ? 'Sign in' : 'Create customer account'}
      </Link>
    </p>
  </div>
}
