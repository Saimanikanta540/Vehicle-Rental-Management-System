import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowRight, CalendarCheck, CarFront, KeyRound } from 'lucide-react'
import InputField from '../components/ui/InputField'
import Button from '../components/ui/Button'
import { dateErrors, safeSearch, today } from '../routes/search'
import VehicleVisual from './VehicleVisual'

const steps = [
  [CarFront, 'Choose a vehicle', 'Compare vehicle types, availability and daily rates in INR.'],
  [CalendarCheck, 'Book and pay', 'Review the rental dates and total fare before you pay. Check your booking for confirmation.'],
  [KeyRound, 'Pick up and drive', 'Confirm handover with our staff on your pickup date and set off.'],
]

const container = 'mx-auto max-w-7xl px-4 py-12 sm:px-6 lg:py-16'

export default function Landing() {
  const navigate = useNavigate()
  const [errors, setErrors] = useState({})

  function search(event) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    const invalid = dateErrors(data.get('pickupDate'), data.get('returnDate'))
    const search = safeSearch(new URLSearchParams(data).toString())
    if (data.get('vehicleType').trim() && !new URLSearchParams(search).has('vehicleType')) {
      invalid.vehicleType = 'Use a vehicle type such as SUV or sedan.'
    }
    setErrors(invalid)
    const first = Object.keys(invalid)[0]
    if (first) return form.elements.namedItem(first).focus()
    navigate('/vehicles' + search)
  }

  return (
    <>
      <section className="border-b border-border bg-surface">
        <div className={container + ' grid items-center gap-10 lg:grid-cols-12'}>
          <div className="min-w-0 space-y-6 lg:col-span-5">
            <h1 className="display-lg text-balance">Your journey. Your choice.</h1>
            <p className="body-lg text-secondary-text">Self-drive cars and SUVs with clear daily rates in INR. Choose your dates and compare vehicles for your trip.</p>
            <form noValidate onSubmit={search} className="grid gap-3 rounded-lg border border-border bg-background p-4 sm:grid-cols-2">
              <InputField required name="pickupDate" label="Pickup date" type="date" min={today()} error={errors.pickupDate} />
              <InputField required name="returnDate" label="Return date" type="date" min={today()} error={errors.returnDate} />
              <InputField name="vehicleType" label="Vehicle type" placeholder="Any type" maxLength={50} error={errors.vehicleType} />
              <div className="grid self-end"><Button type="submit">Find Vehicles</Button></div>
            </form>
          </div>
          <div className="lg:col-span-7"><VehicleVisual hero /></div>
        </div>
      </section>
      <section className={container + ' flex flex-wrap items-center justify-between gap-6'}>
        <div className="space-y-2"><h2 className="headline-lg">Explore vehicles</h2>
          <p className="body-lg text-secondary-text">Compare daily rates and check availability for your dates.</p>
        </div>
        <Link to="/vehicles" className="action text-primary">Browse full fleet <ArrowRight size={18} aria-hidden /></Link>
      </section>
      <section className="border-y border-border bg-surface">
        <div className={container}>
          <h2 className="headline-lg">How renting works</h2>
          <p className="body-lg mt-2 text-secondary-text">Three steps from reservation to the driver’s seat.</p>
          <div className="mt-8 grid gap-8 md:grid-cols-3">
            {steps.map(([Icon, title, copy], index) => <div key={title} className="space-y-3">
              <div className="label-lg flex items-center gap-3 text-primary"><Icon aria-hidden /> Step {index + 1}</div>
              <h3 className="title-lg">{title}</h3><p className="body-lg text-secondary-text">{copy}</p>
            </div>)}
          </div>
        </div>
      </section>
      <section className={container + ' grid gap-8 md:grid-cols-2'}>
        <h2 className="headline-lg max-w-sm text-balance">Built for clarity from booking to return.</h2>
        <div className="space-y-6">
          <div><h3 className="title-lg">Transparent rental pricing</h3><p className="mt-1 text-secondary-text">See the daily rate and total rental charge before you book.</p></div>
          <div><h3 className="title-lg">Documented handovers</h3><p className="mt-1 text-secondary-text">Staff record pickup and return for your reservation.</p></div>
          <div><h3 className="title-lg">Straightforward rental management</h3><p className="mt-1 text-secondary-text">Review dates, booking status and vehicle details in one place.</p></div>
        </div>
      </section>
    </>
  )
}
