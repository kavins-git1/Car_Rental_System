import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { CalendarDays, CarFront, ChevronDown, MapPin, Search, ShieldCheck, WalletCards } from 'lucide-react'
import { Footer } from '../../components/layout/Shell'
import { CarCard } from '../../components/customer/CarCard'
import { Empty, Loading, Notice } from '../../components/common/UI'
import { useQuery } from '../../hooks/useQuery'
import type { Car, Page } from '../../types'
import { today } from '../../utils/format'
import { url } from '../../services/api'

export default function Home() {
  const [location, setLocation] = useState('')
  const [pickupDate, setPickup] = useState('')
  const [returnDate, setReturn] = useState('')
  const [error, setError] = useState('')
  const navigate = useNavigate()
  const { hash } = useLocation()
  const locations = useQuery<string[]>('/cars/locations')
  const cars = useQuery<Page<Car>>('/cars?size=3')

  useEffect(() => {
    if (hash === '#about') document.getElementById('about')?.scrollIntoView({ behavior: 'smooth' })
  }, [hash])

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    const start = String(fields.get('pickupDate') || '')
    const end = String(fields.get('returnDate') || '')
    if ((start || end) && (!start || !end || start >= end)) {
      setError('Choose a return date after pickup.')
      return
    }
    navigate(url('/cars', { location: String(fields.get('location') || ''), pickupDate: start, returnDate: end }))
  }

  return <>
    <section className="hero">
      <div className="hero-inner">
        <h1>Luxury Cars on Rent</h1>
        <form className="hero-search" onSubmit={search}>
          <label>
            <span><MapPin size={17} />Pickup Location<ChevronDown size={15} className="field-chevron" /></span>
            <select name="location" aria-label="Pickup location" value={location} onChange={(event) => setLocation(event.target.value)}>
              <option value="">All locations</option>
              {locations.data?.map((item) => <option key={item}>{item}</option>)}
            </select>
          </label>
          <label><span><CalendarDays size={17} />Pick-up Date</span>
            <input name="pickupDate" type="date" value={pickupDate} min={today()} onChange={(event) => { setPickup(event.target.value); setError('') }} /></label>
          <label><span><CalendarDays size={17} />Return Date</span>
            <input name="returnDate" type="date" value={returnDate} min={pickupDate || today()} onChange={(event) => { setReturn(event.target.value); setError('') }} /></label>
          <button className="button search-submit"><Search size={20} /> Search</button>
        </form>
        {error && <Notice error>{error}</Notice>}
        <img className="hero-car" src="/hero-sedan.png" alt="Silver luxury sedan in side profile" fetchPriority="high" />
      </div>
    </section>
    <section className="content section featured">
      <div className="section-title"><h2>Featured Vehicles</h2><p>Find the right car for your next trip.</p></div>
      {cars.loading && <Loading count={3} />}
      {cars.error && <Notice error>{cars.error} <button className="text-button" onClick={cars.reload}>Try again</button></Notice>}
      {cars.data && (cars.data.items.length
        ? <div className="car-grid">{cars.data.items.map((car) => <CarCard key={car.id} car={car} />)}</div>
        : <Empty title="The fleet is being prepared"><p>Browse the catalog for new listings.</p></Empty>)}
      <Link className="button secondary browse-button" to="/cars">Browse all cars</Link>
    </section>
    <section className="benefits section" id="about">
      <div className="content"><div className="section-title"><h2>Why choose CarRental?</h2></div>
        <div className="benefit-grid">
          <article><CarFront /><h3>Find your fit</h3><p>Choose a car by location, seating capacity, and driving preferences.</p></article>
          <article><CalendarDays /><h3>Check your dates</h3><p>See which cars are available for your pickup and return dates.</p></article>
          <article><WalletCards /><h3>See the full rental price</h3><p>Review the daily rate and rental total before checkout.</p></article>
          <article><ShieldCheck /><h3>Manage your booking</h3><p>Find your rental details, payment status, and cancellation options in one place.</p></article>
        </div>
      </div>
    </section>
    <Footer />
  </>
}
