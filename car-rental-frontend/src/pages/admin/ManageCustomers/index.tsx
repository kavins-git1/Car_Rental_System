import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { AdminHeading } from '../../../components/admin/AdminLayout'
import { Confirm, Empty, Loading, Notice, Pagination, Status } from '../../../components/common/UI'
import { useQuery } from '../../../hooks/useQuery'
import { api, message, url } from '../../../services/api'
import type { Booking, Page, User } from '../../../types'
import { BookingTable } from '../ManageBookings'

export default function ManageCustomers() {
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [target, setTarget] = useState<User>()
  const [feedback, setFeedback] = useState<{ text: string; error?: boolean }>()
  const [busy, setBusy] = useState(false)
  const query = useQuery<Page<User>>(url('/admin/customers', { q: search, page }))

  function filter(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPage(0)
    setSearch(String(new FormData(event.currentTarget).get('q')).trim())
  }
  async function change() {
    if (!target) return
    setTarget(undefined)
    setBusy(true)
    try {
      const status = target.status === 'ACTIVE' ? 'BLOCKED' : 'ACTIVE'
      await api.patch('/admin/customers/' + target.id + '/status', { status })
      setFeedback({ text: target.name + (status === 'BLOCKED' ? ' was blocked.' : ' was reactivated.') })
      query.reload()
    } catch (ex) { setFeedback({ text: message(ex), error: true }) }
    finally { setBusy(false) }
  }
  return <section>
    <AdminHeading title="Manage Customers" description="Review customer accounts and rental history." />
    <form className="table-filter" onSubmit={filter}><label>Search customers<input name="q" maxLength={100} placeholder="Name or email" /></label>
      <button className="button secondary">Search</button></form>
    {feedback && <Notice error={feedback.error}>{feedback.text}</Notice>}
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && (query.data.items.length ? <div className="table-scroll panel"><table>
      <thead><tr><th scope="col">Customer</th><th scope="col">Status</th><th scope="col">Actions</th></tr></thead>
      <tbody>{query.data.items.map((user) => <tr key={user.id}><td>{user.name}<small>{user.email}</small></td><td><Status value={user.status} /></td>
        <td><div className="table-actions"><Link className="text-link" to={'/admin/customers/' + user.id}>Booking history</Link>
          <button className="button secondary" disabled={busy} onClick={() => setTarget(user)}>{user.status === 'ACTIVE' ? 'Block' : 'Reactivate'}</button>
        </div></td></tr>)}</tbody>
    </table></div> : <Empty title="No matching customers" />)}
    {query.data && <Pagination {...query.data} onPage={setPage} />}
    {target && <Confirm title={(target.status === 'ACTIVE' ? 'Block ' : 'Reactivate ') + target.name + '?'}
      onCancel={() => setTarget(undefined)} onConfirm={change}>
      {target.status === 'ACTIVE' ? 'This customer will lose access to their account and active sessions.' : 'This customer will be able to sign in again.'}
    </Confirm>}
  </section>
}

export function CustomerHistory() {
  const { id } = useParams()
  const [page, setPage] = useState(0)
  const query = useQuery<Page<Booking>>(url('/admin/customers/' + id + '/bookings', { page }))
  return <section>
    <Link to="/admin/customers" className="text-link">Back to customers</Link>
    <AdminHeading title="Customer Booking History" description={query.data?.items[0]?.customerName || 'Customer #' + id} />
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && <><BookingTable bookings={query.data.items} /><Pagination {...query.data} onPage={setPage} /></>}
  </section>
}
