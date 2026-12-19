import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { Check } from 'lucide-react'
import { useAuth } from '../context/auth'
import { getVehicle, validId } from '../api/vehicles'
import { bookingAttempt, createBooking, currentBooking, quoteBooking } from '../api/bookings'
import { rentalDates } from '../routes/search'
import { duration, inr } from './rental'
import Button from '../components/ui/Button'
import Card from '../components/ui/Card'
import Alert from '../components/ui/Alert'
import { StatusBadge } from '../components/ui/Badge'
import { LoadingSpinner } from '../components/ui/Loading'
import VehicleVisual from './VehicleVisual'

const messages = {
  PRICE_CHANGED: 'The daily rate changed. Refresh the quote and review the new total before confirming again.',
  OVERLAP: 'This vehicle is already reserved for those dates. Choose a different interval.',
  FLEET_CONFLICT: 'The vehicle changed or is being updated. Check availability again.',
  NOT_AVAILABLE: 'This vehicle is no longer available. Choose another vehicle.',
  PROFILE_REQUIRED: 'Your customer profile is still being set up. Try again after setup completes.',
  CUSTOMER_INVALID: 'Your customer account could not be verified.',
  INVALID_INTERVAL: 'Choose a current or future pickup and a later return.',
  AMOUNT_LIMIT: 'The total exceeds the booking limit. Choose a shorter rental.',
  KEY_REUSED: 'The request key conflicts with another request. Verify your existing bookings before trying again.',
}

function rejection(error) {
  if (Object.hasOwn(messages, error.code)) return messages[error.code]
  if (error.status === 404) return 'Vehicle not found.'
  if (error.status === 403) return 'You do not have permission to book this vehicle.'
  if ([400, 422].includes(error.status)) return 'Check the vehicle and rental dates.'
  if (error.status === 409) return 'The vehicle or rental details changed. Review availability again.'
  return 'Unable to verify the vehicle and quote. Please try again.'
}

function displayDate(value) {
  return new Date(value).toLocaleDateString('en-GB', { timeZone: 'UTC', day: 'numeric', month: 'short', year: 'numeric' })
}

function Summary({ vehicle, quote, edit, locked, children }) {
  const days = quote.days + (quote.days === 1 ? ' day' : ' days')
  return <div className="grid items-start gap-8 wrap-anywhere lg:grid-cols-12">
    <div className="min-w-0 space-y-6 lg:col-span-7">
      <section className="panel grid overflow-hidden sm:grid-cols-12">
        <div className="flex items-center bg-background sm:col-span-5"><VehicleVisual hero /></div>
        <div className="space-y-4 p-5 sm:col-span-7 sm:p-6">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="label-md text-secondary-text">{vehicle.vehicleType}</span>
            {!locked && <StatusBadge status={vehicle.availabilityStatus} />}
          </div>
          <h2 className="headline-md">{vehicle.vehicleName}</h2>
          <p className="text-secondary-text">Registration: {vehicle.registrationNumber}</p>
          <div className="border-t border-border pt-4">
            <p className="body-sm text-secondary-text">Daily rental rate</p>
            <span className="title-lg tabular-nums">{inr(quote.dailyRate)}</span> / day
          </div>
        </div>
      </section>
      <Card header={<div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="title-lg">Rental schedule</h2>
        {!locked && <Link className="label-lg text-primary hover:underline" to={edit}>Change dates</Link>}
      </div>}>
        <dl className="grid gap-5 sm:grid-cols-3">
          {[['Pickup date', displayDate(quote.pickupDate)], ['Return date', displayDate(quote.returnDate)],
            ['Rental duration', days]].map(([label, value]) => <div key={label}>
            <dt className="body-sm text-secondary-text">{label}</dt>
            <dd className="title-md mt-1">{value}</dd>
          </div>)}
        </dl>
      </Card>
    </div>
    <div className="min-w-0 lg:col-span-5">
      <Card header={<h2 className="title-lg border-b border-border pb-4">Price summary</h2>}>
        <dl className="space-y-4 tabular-nums">
          <div className="flex flex-wrap justify-between gap-2"><dt>Daily rental rate</dt><dd>{inr(quote.dailyRate)}</dd></div>
          <div className="flex flex-wrap justify-between gap-2"><dt>Rental duration</dt><dd>{days}</dd></div>
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border pt-4">
            <dt className="title-lg">Total amount (INR)</dt><dd className="headline-lg">{inr(quote.totalAmount)}</dd>
          </div>
        </dl>
        {children}
      </Card>
    </div>
  </div>
}

export default function BookingReview({ attempt, setAttempt }) {
  const { client, userId } = useAuth()
  const { vehicleId } = useParams()
  const { search } = useLocation()
  const navigate = useNavigate()
  const params = new URLSearchParams(search)
  const pickupDate = params.get('pickupDate')
  const returnDate = params.get('returnDate')
  const valid = validId(vehicleId) && params.size === 2 && !!duration(pickupDate, returnDate)
  const edit = validId(vehicleId) ? '/vehicles/' + vehicleId + (valid ? rentalDates({ pickupDate, returnDate }) : '') : '/vehicles'
  const [initial] = useState(attempt)
  const [review, setReview] = useState(initial)
  const [phase, setPhase] = useState(initial ? 'uncertain' : 'vehicle')
  const [message, setMessage] = useState('')
  const [revision, setRevision] = useState(0)
  const mutation = useRef(null)

  useEffect(() => () => mutation.current?.abort(), [])

  useEffect(() => {
    if (!valid || (initial && revision === 0)) return
    const controller = new AbortController()
    const { signal } = controller
    async function load() {
      try {
        const vehicle = await getVehicle(client, vehicleId, '', signal)
        if (signal.aborted) return
        if (vehicle.availabilityStatus !== 'AVAILABLE') {
          setMessage(messages.NOT_AVAILABLE)
          setPhase('blocked')
          return
        }
        setPhase('quote')
        const quote = await quoteBooking(client, { vehicleId, pickupDate, returnDate }, signal)
        if (signal.aborted) return
        setReview({ vehicle, quote })
        setPhase('ready')
      } catch (error) {
        if (signal.aborted) return
        setMessage(rejection(error))
        setPhase('rejected')
      }
    }
    load()
    return () => controller.abort()
  }, [valid, initial, client, vehicleId, pickupDate, returnDate, revision])

  function refresh() {
    setPhase('vehicle')
    setMessage('')
    setReview(null)
    setRevision(value => value + 1)
  }

  async function confirm() {
    if (mutation.current || !['ready', 'uncertain'].includes(phase)) return
    if (!attempt && !duration(pickupDate, returnDate)) {
      setMessage(messages.INVALID_INTERVAL)
      setPhase('blocked')
      return
    }
    const controller = new AbortController()
    mutation.current = controller
    const { signal } = controller
    let pending = attempt ?? bookingAttempt(review.quote, review.vehicle)
    setAttempt(pending)
    setPhase('saving')
    try {
      if (!pending.bookingId) {
        const created = await createBooking(client, pending, userId, signal)
        if (signal.aborted) return
        pending = { ...pending, bookingId: created.bookingId, expiresAt: created.expiresAt }
        setAttempt(pending)
      }
      const current = await currentBooking(client, pending, userId, signal)
      if (signal.aborted) return
      setAttempt(null)
      setPhase('done')
      if (current.bookingStatus === 'EXPIRED' ||
        (current.bookingStatus === 'PENDING_PAYMENT' && Math.min(Date.parse(current.expiresAt), Date.parse(pending.expiresAt)) <= Date.now())) {
        setMessage('This reservation has expired. Return to vehicle details to check availability.')
      } else if (current.bookingStatus !== 'PENDING_PAYMENT' || current.paymentId != null) {
        setMessage('This booking is no longer awaiting payment. Check its current status before booking again.')
      } else {
        navigate('/payment/' + current.bookingId, { replace: true })
      }
    } catch (error) {
      if (signal.aborted) return
      const definitive = !pending.bookingId && ([400, 403, 404, 422].includes(error.status)
        || (error.status === 409 && Object.hasOwn(messages, error.code)))
      if (definitive) {
        setAttempt(null)
        setReview(null)
        setMessage(rejection(error))
        setPhase(error.code === 'KEY_REUSED' ? 'blocked' : 'rejected')
      } else {
        setPhase('uncertain')
      }
    } finally {
      if (mutation.current === controller) mutation.current = null
    }
  }

  const different = attempt && (attempt.body.vehicleId !== vehicleId || attempt.body.pickupDate !== pickupDate
    || attempt.body.returnDate !== returnDate || params.size !== 2)
  const saving = phase === 'saving'
  return <div className="space-y-8">
    <ol aria-label="Booking progress" className="grid grid-cols-3 gap-2 border-b border-border pb-4 sm:gap-6">
      {['Review', 'Payment', 'Confirmation'].map((step, index) =>
        <li key={step} aria-current={index === 0 ? 'step' : undefined}
          className="label-sm flex flex-wrap items-center gap-2 text-secondary-text aria-current:text-primary sm:text-sm">
          <span aria-hidden className={index ? 'grid size-6 place-items-center rounded-full bg-border text-on-surface'
            : 'grid size-6 place-items-center rounded-full bg-primary text-on-primary'}>{index + 1}</span>{step}
        </li>)}
    </ol>
    <div className="space-y-2">
      <h1 className="headline-lg">Review your booking</h1>
      <p className="text-secondary-text">Confirm the selected vehicle, rental dates and daily rate before proceeding to payment.</p>
    </div>
    {different ? <Alert tone="warning">Resolve your earlier reservation before creating another.{' '}
      <Link className="underline" to={'/booking/' + attempt.body.vehicleId + rentalDates(attempt.body)}>Review earlier request</Link>
    </Alert> : !valid && !attempt ? <Alert tone="error">Choose a valid vehicle, pickup date and later return date.</Alert>
      : message ? <div className="space-y-4">
        <Alert tone={phase === 'done' ? 'warning' : 'error'}>{message}</Alert>
        {phase === 'rejected' && <Button onClick={refresh}>Refresh quote</Button>}
      </div> : !review ? <div role="status" className="flex items-center gap-3">
        <LoadingSpinner />{phase === 'quote' ? 'Requesting your quote…' : 'Loading vehicle…'}
      </div> : <Summary {...review} edit={edit} locked={!!attempt}>
        {phase === 'uncertain' ? <Alert tone="warning">{attempt?.bookingId
          ? 'Your reservation was recorded. Check its current status before proceeding.'
          : 'We could not confirm the booking outcome. Retry the same request. Do not create a second reservation.'}</Alert>
          : <p className="body-sm text-secondary-text">This quote does not reserve the vehicle. Confirming creates a temporary hold while you complete payment.</p>}
        <div className="grid gap-2">
          <Button icon={Check} loading={saving} onClick={confirm}>
            {saving ? 'Checking reservation…' : phase === 'uncertain'
              ? attempt?.bookingId ? 'Check reservation status' : 'Retry same request'
              : 'Confirm and Continue to Payment'}
          </Button>
          {saving && <span role="status" className="sr-only">Checking reservation</span>}
          {!attempt && <Link className="action text-primary" to={edit}>Back to Vehicle Details</Link>}
        </div>
      </Summary>}
    {!attempt && (!valid || message) && <Link className="action text-primary" to={edit}>
      {validId(vehicleId) ? 'Back to Vehicle Details' : 'Back to Vehicles'}
    </Link>}
  </div>
}
