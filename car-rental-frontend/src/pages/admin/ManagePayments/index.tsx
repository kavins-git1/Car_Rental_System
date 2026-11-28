import { useState } from 'react'
import { Link } from 'react-router-dom'
import { AdminHeading } from '../../../components/admin/AdminLayout'
import { Empty, Loading, Notice, Pagination, Status } from '../../../components/common/UI'
import { useQuery } from '../../../hooks/useQuery'
import { url } from '../../../services/api'
import type { Page, Payment, PaymentStatus } from '../../../types'
import { label, money } from '../../../utils/format'

const states: PaymentStatus[] = ['CREATED', 'PENDING', 'PAID', 'FAILED', 'REFUNDED']
export default function ManagePayments() {
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const query = useQuery<Page<Payment>>(url('/admin/payments', { status, page }))
  return <section>
    <AdminHeading title="Manage Payments" description="Review Test Mode transactions and refund status." />
    <div className="table-filter"><label>Payment status<select value={status} onChange={(event) => { setPage(0); setStatus(event.target.value) }}>
      <option value="">All statuses</option>{states.map((state) => <option key={state} value={state}>{label(state)}</option>)}
    </select></label></div>
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && (query.data.items.length ? <div className="table-scroll panel"><table>
      <thead><tr><th scope="col">Transaction</th><th scope="col">Booking</th><th scope="col">Amount</th><th scope="col">Method</th><th scope="col">Status</th>
        <th scope="col">Refund</th></tr></thead>
      <tbody>{query.data.items.map((item) => <tr key={item.id}>
        <td>{item.paymentId || item.orderId || 'Payment #' + item.id}</td>
        <td><Link className="text-link" to={'/admin/bookings/' + item.bookingId}>#{item.bookingId}</Link></td>
        <td>{money(item.amount, item.currency)}</td><td>{item.method ? label(item.method) : '—'}</td>
        <td><Status value={item.status} /></td>
        <td>{item.refundStatus ? <Status value={item.refundStatus} /> : item.refundRequired ? 'Queued' : '—'}{item.refundId && <small>{item.refundId}</small>}</td>
      </tr>)}</tbody>
    </table></div> : <Empty title="No matching payments" />)}
    {query.data && <Pagination {...query.data} onPage={setPage} />}
  </section>
}
