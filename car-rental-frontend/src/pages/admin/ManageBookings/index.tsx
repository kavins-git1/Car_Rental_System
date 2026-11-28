import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { AdminHeading } from '../../../components/admin/AdminLayout'
import { Confirm, Empty, Loading, Notice, Pagination, Photo, Status } from '../../../components/common/UI'
import { BookingCard } from '../../../components/customer/BookingCard'
import { useQuery } from '../../../hooks/useQuery'
import { api, message, url } from '../../../services/api'
import type { Booking, BookingStatus, Page } from '../../../types'
import { carName, dateLabel, label, money, today } from '../../../utils/format'

const statuses: BookingStatus[] = ['PENDING', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'REJECTED']
type Transition = { booking: Booking; status: BookingStatus }

export function BookingTable({ bookings, onTransition }: { bookings: Booking[]; onTransition?: (target: Transition) => void }) {
  if (!bookings.length) return <Empty title="No matching bookings" />
  return <div className="table-scroll panel"><table>
    <thead><tr><th scope="col">Car and customer</th><th scope="col">Date Range</th><th scope="col">Total</th>
      <th scope="col">Status</th><th scope="col">Payment</th><th scope="col">Actions</th></tr></thead>
    <tbody>{bookings.map((booking) => {
      const actions: BookingStatus[] = []
      if (booking.cancellable) actions.push('CANCELLED')
      if (booking.status === 'PENDING') actions.push('REJECTED')
      if (booking.status === 'CONFIRMED' && booking.returnDate <= today()) actions.push('COMPLETED')
      return <tr key={booking.id}>
        <td><div className="table-car"><Photo alt="" src={booking.car.image} /><div>{carName(booking.car)}
          <small>#{booking.id} · {booking.customerName}</small></div></div></td>
        <td>{dateLabel(booking.pickupDate)} – {dateLabel(booking.returnDate)}</td>
        <td>{money(booking.total, booking.currency)}</td><td><Status value={booking.status} /></td>
        <td><Status value={booking.payment.status} />{booking.payment.refundRequired && <small>{booking.payment.refundStatus === 'failed' ? 'Refund needs review' : 'Refund pending'}</small>}</td>
        <td><div className="table-actions">
          <Link className="text-link" to={'/admin/bookings/' + booking.id}>Details</Link>
          {onTransition && !!actions.length && <select value="" aria-label={'Update booking ' + booking.id}
            onChange={(event) => onTransition({ booking, status: event.target.value as BookingStatus })}>
            <option value="" disabled>Update status</option>
            {actions.map((status) => <option value={status} key={status}>{label(status)}</option>)}
          </select>}
        </div></td>
      </tr>
    })}</tbody>
  </table></div>
}

export default function ManageBookings() {
  const [filters, setFilters] = useState<Record<string, string>>({})
  const [page, setPage] = useState(0)
  const [target, setTarget] = useState<Transition>()
  const [feedback, setFeedback] = useState<{ text: string; error?: boolean }>()
  const [busy, setBusy] = useState(false)
  const query = useQuery<Page<Booking>>(url('/admin/bookings', { ...filters, page }))

  function filter(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPage(0)
    setFilters(Object.fromEntries([...new FormData(event.currentTarget)].map(([key, value]) => [key, String(value)])))
  }
  async function update() {
    if (!target) return
    setTarget(undefined)
    setBusy(true)
    try {
      await api.patch('/admin/bookings/' + target.booking.id + '/status', { status: target.status })
      setFeedback({ text: 'Booking #' + target.booking.id + ' updated.' })
      query.reload()
    } catch (ex) { setFeedback({ text: message(ex), error: true }) }
    finally { setBusy(false) }
  }
  return <section>
    <AdminHeading title="Manage Bookings" description="Track reservations, see payment status, and update bookings." />
    <form className="table-filter" onSubmit={filter}>
      <label>Search bookings<input name="q" maxLength={100} placeholder="Booking number or customer" /></label>
      <label>Status<select name="status"><option value="">All statuses</option>{statuses.map((status) => <option key={status} value={status}>{label(status)}</option>)}</select></label>
      <label>From<input type="date" name="from" /></label><label>Through<input type="date" name="to" /></label>
      <button className="button secondary">Apply filters</button>
    </form>
    {feedback && <Notice error={feedback.error}>{feedback.text}</Notice>}
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && <><BookingTable bookings={query.data.items} onTransition={busy ? undefined : setTarget} />
      <Pagination {...query.data} onPage={setPage} /></>}
    {target && <Confirm title={'Set booking #' + target.booking.id + ' to ' + label(target.status).toLowerCase() + '?'}
      onCancel={() => setTarget(undefined)} onConfirm={update}>
      {target.status === 'COMPLETED' ? 'Use this once the car has been returned.'
        : 'This will release the reserved dates and queue a full refund for any captured payment.'}
    </Confirm>}
  </section>
}

export function AdminBookingDetails() {
  const { id } = useParams()
  const query = useQuery<Booking>('/admin/bookings/' + id)
  return <section>
    <Link to="/admin/bookings" className="text-link">Back to manage bookings</Link>
    <AdminHeading title={'Booking #' + id} description={query.data?.customerName || 'Reservation details'} />
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && <BookingCard booking={query.data} details={false} admin />}
  </section>
}
