import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, Search } from 'lucide-react'
import { useAuth } from '../context/auth'
import { getVehicle, getVehicles } from '../api/vehicles'
import { dateErrors, rentalDates, safeSearch, today } from '../routes/search'
import { duration, inr } from './rental'
import Alert from '../components/ui/Alert'
import { StatusBadge } from '../components/ui/Badge'
import Button from '../components/ui/Button'
import Card from '../components/ui/Card'
import InputField from '../components/ui/InputField'
import { EmptyState, Skeleton } from '../components/ui/Loading'
import VehicleVisual from './VehicleVisual'

function failure(error, dated) {
  if (error.status === 404) return 'Vehicle not found.'
  if (error.status === 403) return 'You do not have access to this vehicle information.'
  if ([400, 422].includes(error.status)) return 'Check the filters and rental dates.'
  if (error.kind === 'network') return 'Network unavailable. Check your connection.'
  if (error.kind === 'timeout') return 'The request timed out.'
  if (dated) return 'We could not verify availability for these dates.'
  return 'Vehicle information is temporarily unavailable.'
}

// App remounts the route on navigation. Each visit owns one read and its retries.
function useVehicles(id, search, blocked) {
  const { client } = useAuth()
  const [result, setResult] = useState({})
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    if (blocked) return
    const controller = new AbortController()
    const { signal } = controller
    const request = id ? getVehicle(client, id, search, signal) : getVehicles(client, search, signal)
    request.then(data => {
      if (!signal.aborted) setResult({ data })
    }).catch(error => {
      if (!signal.aborted && !error.cancelled) setResult({ error })
    })
    return () => controller.abort()
  }, [client, id, search, blocked, attempt])
  function retry() {
    setResult({})
    setAttempt(value => value + 1)
  }
  return { ...result, retry }
}

function Pending({ error, retry, dated }) {
  if (error) return <div className="space-y-4">
    <Alert tone="error">{failure(error, dated)}</Alert>
    {![403, 404].includes(error.status) && <Button onClick={retry}>Retry</Button>}
  </div>
  return <div role="status" className="space-y-4">
    <p>Loading vehicle information…</p>
    <Skeleton /><Skeleton /><Skeleton />
  </div>
}

function dateMessage(vehicle) {
  if (vehicle.availabilityStatus !== 'AVAILABLE' || vehicle.available === false) return 'Unavailable for these dates'
  return vehicle.available === true ? 'Available for these dates' : 'Availability unknown'
}

function Results({ data, search, dates }) {
  const { items, page, size, total } = data
  const pages = Math.ceil(total / size)
  const vehicles = items.filter(item => item.availabilityStatus === 'AVAILABLE')
  const navigate = useNavigate()
  function changePage(index) {
    const params = new URLSearchParams(search)
    params.set('page', index)
    navigate('/vehicles?' + params)
  }
  if (!vehicles.length) return <div className="panel p-5 text-center" role="status">
    <EmptyState>{page > 0 ? 'This page no longer has vehicles.' : search
      ? 'No matching vehicles. Try different dates or filters.' : 'No vehicles are currently available.'}</EmptyState>
    {page > 0 && <Button onClick={() => changePage(0)}>First page</Button>}
  </div>
  return <>
    <div className="grid items-stretch gap-6 md:grid-cols-2 lg:grid-cols-3">
      {vehicles.map(vehicle => <article className="panel flex min-w-0 flex-col overflow-hidden wrap-anywhere" key={vehicle.vehicleId}>
        <VehicleVisual hero />
        <div className="flex flex-1 flex-col gap-4 p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="label-md text-secondary-text">{vehicle.vehicleType}</span>
            <StatusBadge status={vehicle.availabilityStatus} />
          </div>
          <h2 className="title-lg">{vehicle.vehicleName}</h2>
          <p className="body-sm text-secondary-text">{dates ? dateMessage(vehicle) : 'Select dates to check availability'}</p>
          <div className="mt-auto flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
            <p><span className="title-lg tabular-nums">{inr(vehicle.pricePerDay)}</span> per day</p>
            <Link className="action bg-primary text-on-primary hover:opacity-90"
              aria-label={'View Details for ' + vehicle.vehicleName}
              state={{ list: search }} to={'/vehicles/' + vehicle.vehicleId + dates}>View Details</Link>
          </div>
        </div>
      </article>)}
    </div>
    <nav aria-label="Vehicle pages" className="flex flex-wrap items-center justify-between gap-3 border-t border-border pt-5">
      <span>Showing {page * size + 1}–{page * size + items.length} of {total} vehicles</span>
      <div className="flex flex-wrap items-center gap-3">
        <Button variant="secondary" disabled={!page} onClick={() => changePage(page - 1)}>Previous</Button>
        <span aria-current="page">Page {page + 1} of {pages}</span>
        <Button variant="secondary" disabled={page + 1 >= pages || page >= 21474835} onClick={() => changePage(page + 1)}>Next</Button>
      </div>
    </nav>
  </>
}

function Details({ vehicle, checked, dates, children }) {
  const navigate = useNavigate()
  const { pickupDate, returnDate } = Object.fromEntries(new URLSearchParams(dates))
  const days = checked ? duration(pickupDate, returnDate) : 0
  const ready = days > 0 && vehicle.available === true && vehicle.availabilityStatus === 'AVAILABLE'
  function continueBooking() {
    if (ready && duration(pickupDate, returnDate)) navigate('/booking/' + vehicle.vehicleId + dates)
  }
  return <div className="grid items-start gap-8 wrap-anywhere lg:grid-cols-12">
    <div className="min-w-0 space-y-6 lg:col-span-7">
      <VehicleVisual hero />
      <div className="space-y-2">
        <p className="label-lg text-secondary-text">{vehicle.vehicleType}</p>
        <h1 className="display-md">{vehicle.vehicleName}</h1>
        <p>Operational status <StatusBadge status={vehicle.availabilityStatus} /></p>
      </div>
      <dl className="grid gap-6 border-t border-border pt-6 sm:grid-cols-3">
        {[['Vehicle type', vehicle.vehicleType], ['Registration', vehicle.registrationNumber],
          ['Daily rate', inr(vehicle.pricePerDay) + ' / day']].map(([label, value]) =>
          <div key={label}><dt className="body-sm text-secondary-text">{label}</dt><dd className="title-md mt-1">{value}</dd></div>)}
      </dl>
    </div>
    <div className="min-w-0 lg:col-span-5">
      <Card>
        <p><span className="headline-lg tabular-nums">{inr(vehicle.pricePerDay)}</span> / day</p>
        <p className="body-sm text-secondary-text">INR daily rate</p>
        {children}
        <p role="status" className="label-lg">{vehicle.availabilityStatus !== 'AVAILABLE' ? 'This vehicle is unavailable.'
          : days ? dateMessage(vehicle) : 'Check your rental dates before continuing.'}</p>
        {days > 0 && <dl className="space-y-3 border-y border-border py-4 tabular-nums">
          <div className="flex flex-wrap justify-between gap-2"><dt>Rental duration</dt><dd>{days} {days === 1 ? 'day' : 'days'}</dd></div>
          <div className="flex flex-wrap justify-between gap-2"><dt>Daily rate</dt><dd>{inr(vehicle.pricePerDay)}</dd></div>
          <div className="title-lg flex flex-wrap justify-between gap-2"><dt>Estimated rental cost</dt><dd>{inr(vehicle.pricePerDay, days)}</dd></div>
        </dl>}
        <div className="grid"><Button disabled={!ready} onClick={continueBooking}>Continue to Booking</Button></div>
        <p className="body-sm text-secondary-text">Checking availability does not reserve this vehicle. The final quote comes from the booking service.</p>
      </Card>
    </div>
  </div>
}

export default function Vehicles() {
  const { vehicleId } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const raw = new URLSearchParams(location.search)
  const search = safeSearch(location.search)
  const filters = Object.fromEntries(new URLSearchParams(search))
  const dates = rentalDates(filters)
  const invalidDates = !dates && (raw.has('pickupDate') || raw.has('returnDate'))
  const { data, error, retry } = useVehicles(vehicleId, vehicleId ? dates : search, invalidDates)
  const [values, setValues] = useState(filters)
  const [errors, setErrors] = useState({})
  const [edited, setEdited] = useState(false)

  function input(name) {
    return { name, value: values[name] ?? '', error: errors[name], onChange: event => {
      setValues({ ...values, [name]: event.target.value })
      setEdited(true)
    } }
  }

  function apply(event) {
    event.preventDefault()
    const { pickupDate, returnDate } = values
    const invalid = vehicleId || pickupDate || returnDate ? dateErrors(pickupDate, returnDate) : {}
    if (event.currentTarget.elements.pickupDate.validity.badInput) invalid.pickupDate = 'Enter a valid pickup date.'
    if (event.currentTarget.elements.returnDate.validity.badInput) invalid.returnDate = 'Enter a valid return date.'
    const params = new URLSearchParams(values)
    params.delete('page')
    const next = vehicleId ? rentalDates(values) : safeSearch(params.toString())
    const accepted = new URLSearchParams(next)
    if (!vehicleId) {
      for (const key of ['q', 'vehicleType', 'maxPrice']) {
        if (values[key]?.trim() && !accepted.has(key)) invalid[key] = key === 'maxPrice'
          ? 'Enter a positive amount up to 99999999.99 with at most two decimals.' : 'Enter a valid vehicle search term.'
      }
    }
    setErrors(invalid)
    const first = Object.keys(invalid)[0]
    if (first) return event.currentTarget.elements.namedItem(first).focus()
    if (next === location.search && !invalidDates) {
      setEdited(false)
      if (vehicleId || error) retry()
    } else navigate(location.pathname + next, { state: vehicleId ? { list: safeSearch(location.state?.list) } : null })
  }

  const form = <form onSubmit={apply} noValidate className="space-y-5">
    {invalidDates && <Alert tone="warning">Select a valid pickup and return date.</Alert>}
    <div className={vehicleId ? 'grid gap-3 sm:grid-cols-2 lg:grid-cols-1 xl:grid-cols-2' : 'grid items-end gap-3 sm:grid-cols-3 lg:grid-cols-6'}>
      {!vehicleId && <div className="space-y-2 sm:col-span-3">
        <h1 className="display-md">Available vehicles</h1>
        <p role="status" className="body-lg text-secondary-text">{data ? data.total + (data.total === 1 ? ' vehicle' : ' vehicles') : 'Search the fleet'}
          {dates && ' for ' + filters.pickupDate + ' – ' + filters.returnDate}</p>
      </div>}
      <InputField {...input('pickupDate')} type="date" min={today()} label="Pickup date" required={!!vehicleId} />
      <InputField {...input('returnDate')} type="date" min={today()} label="Return date" required={!!vehicleId} />
      <div className={vehicleId ? 'grid sm:col-span-2 lg:col-span-1 xl:col-span-2' : 'grid self-end'}>
        <Button type="submit">{vehicleId ? 'Check availability' : 'Find Vehicles'}</Button>
      </div>
    </div>
    {!vehicleId && <div className="panel grid gap-4 p-4 sm:grid-cols-2 lg:grid-cols-4">
      <InputField {...input('q')} label="Name or registration" leading={Search} maxLength={100} placeholder="Search vehicles" />
      <InputField {...input('vehicleType')} label="Vehicle type" maxLength={50} placeholder="All types" />
      <InputField {...input('maxPrice')} label="Maximum daily rate (₹)" inputMode="decimal" placeholder="Any price" />
      <div className="self-end"><Button variant="tertiary" onClick={() => {
        if (location.search) navigate('/vehicles')
        else { setValues({}); setErrors({}); setEdited(false) }
      }}>Clear filters</Button></div>
    </div>}
  </form>

  if (vehicleId) return <div className="space-y-6">
    <Link className="action text-primary" to={'/vehicles' + safeSearch(location.state?.list)}><ArrowLeft size={16} /> Vehicles</Link>
    {data ? <Details vehicle={data} checked={!edited} dates={dates}>{form}</Details> : <>
      <h1 className="display-md">Vehicle Details</h1>
      {(invalidDates || error) && form}
      {!invalidDates && <Pending error={error} retry={retry} dated={!!dates} />}
    </>}
  </div>

  return <div className="space-y-6">
    {form}
    {invalidDates ? null : data ? <Results data={data} search={search} dates={dates} />
      : <Pending error={error} retry={retry} dated={!!dates} />}
  </div>
}
