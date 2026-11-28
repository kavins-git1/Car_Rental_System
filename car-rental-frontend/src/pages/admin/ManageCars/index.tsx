import { useState, type FormEvent } from 'react'
import { Eye, Pencil, Plus, Trash2 } from 'lucide-react'
import { Link } from 'react-router-dom'
import { AdminHeading } from '../../../components/admin/AdminLayout'
import { Confirm, Empty, Loading, Notice, Pagination, Photo, Status } from '../../../components/common/UI'
import { useQuery } from '../../../hooks/useQuery'
import { api, message, url } from '../../../services/api'
import type { Car, CarStatus, Page } from '../../../types'
import { carName, categories, label, money } from '../../../utils/format'

const states: CarStatus[] = ['ACTIVE', 'INACTIVE', 'MAINTENANCE', 'ARCHIVED']

export default function ManageCars() {
  const [filters, setFilters] = useState<Record<string, string>>({})
  const [page, setPage] = useState(0)
  const [target, setTarget] = useState<Car>()
  const [busy, setBusy] = useState<number>()
  const [feedback, setFeedback] = useState<{ text: string; error?: boolean }>()
  const query = useQuery<Page<Car>>(url('/admin/cars', { ...filters, page, size: 12 }))

  function filter(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPage(0)
    setFilters(Object.fromEntries([...new FormData(event.currentTarget)].map(([key, value]) => [key, String(value)])))
  }

  async function change(car: Car, status?: CarStatus) {
    setTarget(undefined)
    setBusy(car.id)
    setFeedback(undefined)
    try {
      if (status) await api.patch('/admin/cars/' + car.id + '/status', { status })
      else await api.delete('/admin/cars/' + car.id)
      setFeedback({ text: carName(car) + (status ? ' is now ' + label(status).toLowerCase() + '.' : ' was archived.') })
      query.reload()
    } catch (ex) { setFeedback({ text: message(ex), error: true }) }
    finally { setBusy(undefined) }
  }

  return <section>
    <div className="heading-row admin-title-row">
      <AdminHeading title="Manage Cars" description="View your fleet, edit listings, and manage availability." />
      <Link className="button" to="/admin/cars/new"><Plus size={18} /> Add car</Link>
    </div>
    <form className="table-filter" onSubmit={filter}>
      <label>Search cars<input name="q" maxLength={100} placeholder="Make, model, or location" /></label>
      <label>Category<select name="category"><option value="">All categories</option>{categories.map((category) => <option key={category}>{category}</option>)}</select></label>
      <label>Status<select name="status"><option value="">All statuses</option>{states.map((status) => <option value={status} key={status}>{label(status)}</option>)}</select></label>
      <button className="button secondary">Apply filters</button>
    </form>
    {feedback && <Notice error={feedback.error}>{feedback.text}</Notice>}
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {query.data && (query.data.items.length ? <div className="table-scroll panel"><table>
      <thead><tr><th scope="col">Car</th><th scope="col">Category</th><th scope="col">Price</th><th scope="col">Status</th><th scope="col">Actions</th></tr></thead>
      <tbody>{query.data.items.map((car) => <tr key={car.id}>
        <td><div className="table-car"><Photo alt="" src={car.images[0]?.url} /><div>{carName(car)}<small>{car.seats} seats · {car.transmission}</small></div></div></td>
        <td>{car.category}</td><td>{money(car.dailyPrice)} / day</td><td><Status value={car.status} /></td>
        <td><div className="table-actions">
          <Link className="icon-button" aria-label={'View ' + carName(car)} to={'/admin/cars/' + car.id}><Eye size={18} /></Link>
          {car.status !== 'ARCHIVED' && <>
            <Link className="icon-button" aria-label={'Edit ' + carName(car)} to={'/admin/cars/' + car.id + '/edit'}><Pencil size={17} /></Link>
            <select aria-label={'Change status for ' + carName(car)} value={car.status} disabled={busy !== undefined}
              onChange={(event) => change(car, event.target.value as CarStatus)}>
              {states.filter((state) => state !== 'ARCHIVED').map((state) => <option value={state} key={state}>{label(state)}</option>)}
            </select>
            <button className="icon-button" aria-label={'Archive ' + carName(car)} disabled={busy !== undefined} onClick={() => setTarget(car)}><Trash2 size={17} /></button>
          </>}
        </div></td>
      </tr>)}</tbody>
    </table></div> : <Empty title="No matching cars"><Link className="button secondary" to="/admin/cars/new">Add a car</Link></Empty>)}
    {query.data && <Pagination {...query.data} onPage={setPage} />}
    {target && <Confirm title={'Archive ' + carName(target) + '?'} onCancel={() => setTarget(undefined)} onConfirm={() => change(target)}>
      The listing will be removed from the catalog. Existing booking records will remain available.
    </Confirm>}
  </section>
}

export function AdminCarDetails({ car }: { car: Car }) {
  return <section>
    <Link className="text-link" to="/admin/cars">Back to manage cars</Link>
    <div className="heading-row admin-title-row">
      <AdminHeading title={carName(car)} description={car.manufactureYear + ' · ' + car.category + ' · ' + car.location} />
      {car.status !== 'ARCHIVED' && <Link className="button secondary" to={'/admin/cars/' + car.id + '/edit'}>Edit car</Link>}
    </div>
    <Status value={car.status} />
    <div className="admin-photo-grid">{car.images.map((photo) => <Photo key={photo.id} alt={carName(car)} src={photo.url} />)}</div>
    <p>{car.seats} seats · {car.transmission} · {car.fuelType} · {money(car.dailyPrice)} / day</p><p className="description">{car.description}</p>
    {car.status === 'ACTIVE' && <Link className="text-link" to={'/cars/' + car.id}>Open public listing</Link>}
  </section>
}
