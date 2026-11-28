import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft } from 'lucide-react'
import { BookingCard } from '../../components/customer/BookingCard'
import { Confirm, Empty, Loading, Notice, Pagination } from '../../components/common/UI'
import { Footer } from '../../components/layout/Shell'
import { useQuery } from '../../hooks/useQuery'
import { api, message } from '../../services/api'
import type { Booking, Page } from '../../types'

export default function MyBookings() {
  const [page, setPage] = useState(0)
  const bookings = useQuery<Page<Booking>>('/bookings/my?page=' + page)
  return <>
    <section className="wide section bookings-page">
      <h1>My Bookings</h1><p className="lead">View and manage your car bookings.</p>
      {bookings.loading && <Loading />}
      {bookings.error && <Notice error>{bookings.error} <button className="text-button" onClick={bookings.reload}>Try again</button></Notice>}
      {bookings.data && (bookings.data.items.length
        ? <div className="booking-list">{bookings.data.items.map((booking) => <BookingCard key={booking.id} booking={booking} />)}</div>
        : <Empty title="You have no bookings yet"><Link to="/cars" className="button">Browse cars</Link></Empty>)}
      {bookings.data && <Pagination {...bookings.data} onPage={setPage} />}
    </section>
    <Footer />
  </>
}

export function MyBookingDetails() {
  const { id } = useParams()
  const query = useQuery<Booking>('/bookings/' + id)
  const [confirm, setConfirm] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [cancellation, setCancellation] = useState('')

  async function cancel() {
    setConfirm(false)
    setBusy(true)
    setError('')
    try {
      const { data } = await api.patch<Booking>('/bookings/' + id + '/cancel')
      setCancellation(data.payment.refundRequired ? 'Booking cancelled. The full refund has been queued.' : 'Booking cancelled.')
      query.reload()
    } catch (ex) { setError(message(ex)) }
    finally { setBusy(false) }
  }

  return <section className="wide section bookings-page">
    <Link className="back-link" to="/my-bookings"><ArrowLeft size={18} /> Back to my bookings</Link>
    <h1>Booking #{id}</h1>
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && <BookingCard booking={query.data} details={false} />}
    {cancellation && <Notice>{cancellation}</Notice>}
    {error && <Notice error>{error}</Notice>}
    {query.data?.cancellable && !cancellation && <button className="button secondary" disabled={busy} onClick={() => setConfirm(true)}>Cancel booking</button>}
    {confirm && <Confirm title="Cancel this booking?" onCancel={() => setConfirm(false)} onConfirm={cancel}>
      This will release your dates. If a payment was captured, the app will request a full refund through Razorpay.
    </Confirm>}
  </section>
}
