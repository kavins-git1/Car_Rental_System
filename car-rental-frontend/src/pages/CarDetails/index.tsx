import { useState, type FormEvent } from 'react'
import { ArrowLeft, CalendarDays, Fuel, MapPin, Settings2, Users } from 'lucide-react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useSelector } from 'react-redux'
import { Loading, Notice, Photo } from '../../components/common/UI'
import { Footer } from '../../components/layout/Shell'
import { useQuery } from '../../hooks/useQuery'
import { api, message, url } from '../../services/api'
import { carName, money, today } from '../../utils/format'
import type { Availability, Booking, Car } from '../../types'
import type { RootState } from '../../redux/store'

export default function CarDetails() {
  const { id } = useParams()
  const [params] = useSearchParams()
  const [pickupDate, setPickup] = useState(params.get('pickupDate') || '')
  const [returnDate, setReturn] = useState(params.get('returnDate') || '')
  const [selected, setSelected] = useState(0)
  const [checking, setChecking] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const navigate = useNavigate()
  const location = useLocation()
  const user = useSelector((state: RootState) => state.auth.session?.user)
  const car = useQuery<Car>('/cars/' + id)
  const dates = { pickupDate, returnDate }
  const availabilityUrl = url('/cars/' + id + '/availability', dates)
  const availability = useQuery<Availability>(checking === availabilityUrl ? checking : null)
  const available = availability.data?.available

  function check(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    const start = String(fields.get('pickupDate') || '')
    const end = String(fields.get('returnDate') || '')
    if (!start || !end || start >= end || start < today()) {
      setError('Choose a pickup date today or later and a return date after pickup.')
      return
    }
    setError('')
    setPickup(start)
    setReturn(end)
    const checkedUrl = url('/cars/' + id + '/availability', { pickupDate: start, returnDate: end })
    if (checking === checkedUrl) availability.reload()
    else setChecking(checkedUrl)
  }

  async function book() {
    if (!user) {
      navigate('/login', { state: { from: url(location.pathname, dates) } })
      return
    }
    setBusy(true)
    setError('')
    try {
      const { data } = await api.post<Booking>('/bookings', { carId: Number(id), ...dates })
      navigate('/payment/' + data.id)
    } catch (ex) {
      setError(message(ex))
      availability.reload()
    } finally { setBusy(false) }
  }

  const vehicle = car.data
  return <>
    <div className="wide section detail-page">
      <Link to="/cars" className="back-link"><ArrowLeft size={18} /> Back to all cars</Link>
      {car.loading && <Loading />}
      {car.error && <Notice error>{car.error} <button className="text-button" onClick={car.reload}>Try again</button></Notice>}
      {vehicle && <div className="detail-grid">
        <article>
          <Photo className="detail-media" src={(vehicle.images[selected] || vehicle.images[0])?.url} alt={carName(vehicle)} />
          {vehicle.images.length > 1 && <div className="gallery" aria-label="Vehicle photos">{vehicle.images.map((photo, index) =>
            <button className="gallery-button" type="button" aria-label={'Select photo ' + (index + 1)} aria-pressed={selected === index}
              key={photo.id} onClick={() => setSelected(index)}><Photo src={photo.url} alt="" /></button>)}</div>}
          <h1>{carName(vehicle)}</h1><p className="muted">{vehicle.manufactureYear} · {vehicle.category}</p>
          <div className="vehicle-specs">
            <span><Users />{vehicle.seats} seats</span><span><Fuel />{vehicle.fuelType}</span>
            <span><Settings2 />{vehicle.transmission}</span><span><MapPin />{vehicle.location}</span>
          </div>
          <h2>Description</h2><p className="description">{vehicle.description}</p>
        </article>
        <aside className="reservation panel">
          <div className="reserve-price"><strong>{money(vehicle.dailyPrice)}</strong><span>per day</span></div>
          <form onSubmit={check}>
            <label>Pickup Date<input name="pickupDate" type="date" required min={today()} value={pickupDate} onChange={(event) => { setPickup(event.target.value); setError('') }} /></label>
            <label>Return Date<input name="returnDate" type="date" required min={pickupDate || today()} value={returnDate} onChange={(event) => { setReturn(event.target.value); setError('') }} /></label>
            <button className="button secondary" disabled={availability.loading}><CalendarDays size={17} />{availability.loading ? 'Checking…' : 'Check availability'}</button>
          </form>
          {availability.error && <Notice error>{availability.error}</Notice>}
          {availability.data && (available
            ? <p className="reserve-total"><span>{availability.data.days} rental days</span><strong>{money(availability.data.total)}</strong></p>
            : <Notice error>This car is booked for part of that date range.</Notice>)}
          {error && <Notice error>{error}</Notice>}
          {user && user.role !== 'CUSTOMER'
            ? <p className="muted">Sign in as a customer to reserve a car.</p>
            : <button className="button" type="button" disabled={!available || busy} onClick={book}>{busy ? 'Reserving…' : 'Book Now'}</button>}
          <p className="reserve-note">Pickup and return at {vehicle.location}</p>
        </aside>
      </div>}
    </div>
    <Footer />
  </>
}
