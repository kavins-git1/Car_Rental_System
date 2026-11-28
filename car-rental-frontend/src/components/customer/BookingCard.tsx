import { CalendarDays, MapPin } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { Booking } from '../../types'
import { carName, dateLabel, money } from '../../utils/format'
import { Photo, Status } from '../common/UI'

export function BookingCard({ booking, details = true, admin = false }: { booking: Booking; details?: boolean; admin?: boolean }) {
  const name = carName(booking.car)
  const canPay = booking.status === 'PENDING' && new Date(booking.expiresAt).getTime() > Date.now()
  return <article className="booking-card panel">
    <div className="booking-vehicle"><Photo src={booking.car.image} alt={name} /><h2>{name}</h2>
      <p>{booking.car.manufactureYear} · {booking.car.category} · {booking.car.location}</p></div>
    <div className="booking-meta">
      <div className="badges"><span className="pill">Booking #{booking.id}</span><Status value={booking.status} /></div>
      <div><CalendarDays /><p>Rental period<strong>{dateLabel(booking.pickupDate)} – {dateLabel(booking.returnDate)}</strong></p></div>
      <div><MapPin /><p>Pick-up location<strong>{booking.pickupLocation}</strong></p></div>
      <div><MapPin /><p>Return location<strong>{booking.returnLocation}</strong></p></div>
      <div className="badges">Payment <Status value={booking.payment.status} /></div>
      {booking.payment.refundRequired && <p>{booking.payment.refundStatus === 'failed' ? 'Refund needs review' : 'Refund in progress'}</p>}
    </div>
    <div className="booking-total"><span>Total price</span><strong>{money(booking.total, booking.currency)}</strong>
      <span>Booked on {dateLabel(booking.createdAt)}</span>
      {admin && <span>Customer · {booking.customerName}</span>}
      {details && <Link className="button secondary" to={(admin ? '/admin/bookings/' : '/my-bookings/') + booking.id}>View details</Link>}
      {canPay && !admin && <Link className="button" to={'/payment/' + booking.id}>Continue to payment</Link>}
    </div>
  </article>
}
