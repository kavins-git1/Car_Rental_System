import { Fuel, MapPin, Settings2, Users } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { Car } from '../../types'
import { carName, money } from '../../utils/format'
import { Photo } from '../common/UI'

export function CarCard({ car, dates }: { car: Car; dates?: URLSearchParams }) {
  const suffix = dates?.size ? '?' + dates.toString() : ''
  return <Link className="car-card" to={'/cars/' + car.id + suffix}>
    <div className="car-card-media">
      <Photo src={car.images[0]?.url} alt={carName(car)} />
      <span className="available-badge">Available</span>
      <span className="car-price"><strong>{money(car.dailyPrice)}</strong> / day</span>
    </div>
    <div className="car-card-body"><h3>{carName(car)}</h3><p>{car.category} · {car.manufactureYear}</p>
      <div className="car-specs">
        <span><Users />{car.seats} seats</span><span><Fuel />{car.fuelType}</span>
        <span><Settings2 />{car.transmission}</span><span><MapPin />{car.location}</span>
      </div>
    </div>
  </Link>
}
