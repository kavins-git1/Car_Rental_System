import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ImagePlus } from 'lucide-react'
import { AdminHeading } from '../../../components/admin/AdminLayout'
import { Confirm, Loading, Notice, Photo } from '../../../components/common/UI'
import { useQuery } from '../../../hooks/useQuery'
import { api, message } from '../../../services/api'
import type { Car, CarInput } from '../../../types'
import { categories, fuels, transmissions } from '../../../utils/format'
import { AdminCarDetails } from '../ManageCars'

export default function AddCar() { return <Editor /> }

export function ExistingCar({ edit = false }: { edit?: boolean }) {
  const { id } = useParams()
  const query = useQuery<Car>('/admin/cars/' + id)
  if (query.loading) return <Loading />
  if (query.error) return <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>
  if (!query.data) return null
  return edit ? <Editor key={id} existing={query.data} /> : <AdminCarDetails car={query.data} />
}

function Editor({ existing }: { existing?: Car }) {
  const navigate = useNavigate()
  const [vehicle, setVehicle] = useState(existing)
  const [files, setFiles] = useState<File[]>([])
  const [primary, setPrimary] = useState(-1)
  const [busy, setBusy] = useState(false)
  const [remove, setRemove] = useState<number>()
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [inputKey, setInputKey] = useState(0)

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const controls = new FormData(event.currentTarget)
    const value = (key: string) => String(controls.get(key) || '').trim()
    const input: CarInput = {
      brand: value('brand'), model: value('model'), manufactureYear: Number(value('year')), dailyPrice: Number(value('price')),
      category: value('category'), transmission: value('transmission'), fuelType: value('fuelType'),
      seats: Number(value('seats')), location: value('location'), description: value('description'),
    }
    const submitter = (event.nativeEvent as SubmitEvent).submitter as HTMLButtonElement | null
    const publish = submitter?.value === 'publish'
    setError('')
    if (publish && !vehicle?.images.length && !files.length) { setError('Add at least one photo to publish this car.'); return }
    setBusy(true)
    try {
      const { data } = vehicle
        ? await api.put<Car>('/admin/cars/' + vehicle.id, input)
        : await api.post<Car>('/admin/cars', input)
      setVehicle(data)
      if (files.length) {
        const form = new FormData()
        files.forEach((file) => form.append('files', file))
        form.append('primary', String(primary))
        const uploaded = await api.post<Car>('/admin/cars/' + data.id + '/images', form)
        setVehicle(uploaded.data)
        setFiles([])
        setPrimary(-1)
        setInputKey((key) => key + 1)
      }
      if (publish && data.status !== 'ACTIVE') await api.patch('/admin/cars/' + data.id + '/status', { status: 'ACTIVE' })
      navigate('/admin/cars/' + data.id)
    } catch (ex) { setError(message(ex)) }
    finally { setBusy(false) }
  }

  async function imageAction(id: number, action: 'primary' | 'delete') {
    if (!vehicle) return
    setRemove(undefined)
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const path = '/admin/cars/' + vehicle.id + '/images/' + id
      const { data } = action === 'primary' ? await api.patch<Car>(path + '/primary') : await api.delete<Car>(path)
      setVehicle(data)
      setNotice(action === 'primary' ? 'Cover image updated.' : 'Image removed.')
    } catch (ex) { setError(message(ex)) }
    finally { setBusy(false) }
  }

  if (existing?.status === 'ARCHIVED') return <Notice error>Archived cars cannot be edited. <Link className="text-link" to="/admin/cars">Manage cars</Link></Notice>

  function options(values: string[], current?: string) {
    return (current && !values.includes(current) ? [current, ...values] : values).map((value) => <option key={value}>{value}</option>)
  }
  return <section className="car-editor">
    <AdminHeading title={existing ? 'Edit Car' : 'Add New Car'} description="Enter the car’s specifications, price, location, and photos." />
    <form onSubmit={save}>
      {vehicle?.images.length ? <div className="editor-photos">{vehicle.images.map((photo, index) => <div className="panel" key={photo.id}>
        <Photo src={photo.url} alt={'Vehicle photo ' + (index + 1)} />
        {photo.primaryImage ? <span className="pill">Cover image</span> : <button type="button" className="text-button" disabled={busy}
          onClick={() => imageAction(photo.id, 'primary')}>Make cover</button>}
        <button type="button" className="text-button" disabled={busy} onClick={() => setRemove(photo.id)}>Remove</button>
      </div>)}</div> : null}
      <label className="upload-box"><ImagePlus /><span><strong>Upload car photos</strong><small>JPEG or PNG · up to 5 MB each</small></span>
        <input key={inputKey} type="file" multiple accept="image/jpeg,image/png" aria-label="Upload car photos" onChange={(event) => {
          setError('')
          const picked = Array.from(event.target.files || [])
          if (picked.length > 5 || picked.length + (vehicle?.images.length || 0) > 8
            || picked.some((file) => file.size > 5 * 1024 * 1024 || !['image/jpeg', 'image/png'].includes(file.type))) {
            setError('Choose up to five JPEG or PNG images under 5 MB each, with eight total per car.')
            setFiles([])
            event.target.value = ''
            return
          }
          setFiles(picked)
          setPrimary(picked.length && !vehicle?.images.length ? 0 : -1)
        }} />
      </label>
      {!!files.length && <label>Cover photo<select value={primary} onChange={(event) => setPrimary(Number(event.target.value))}>
        <option value={-1}>{vehicle?.images.length ? 'Keep current cover' : 'Use first upload'}</option>
        {files.map((file, index) => <option key={index} value={index}>{file.name}</option>)}
      </select></label>}
      <div className="form-grid two">
        <label>Brand<input name="brand" placeholder="e.g. BMW, Mercedes, Audi" required maxLength={60} defaultValue={existing?.brand} /></label>
        <label>Model<input name="model" placeholder="e.g. X5, E-Class, M4" required maxLength={80} defaultValue={existing?.model} /></label>
      </div>
      <div className="form-grid">
        <label>Year<input name="year" type="number" required min={1900} max={new Date().getFullYear() + 1} defaultValue={existing?.manufactureYear} /></label>
        <label>Daily Price (₹)<input name="price" type="number" required min={1} max={9999999999.99} step=".01" defaultValue={existing?.dailyPrice} /></label>
        <label>Category<select name="category" required defaultValue={existing?.category || ''}><option value="">Select category</option>{options(categories, existing?.category)}</select></label>
        <label>Transmission<select name="transmission" required defaultValue={existing?.transmission || ''}><option value="">Select transmission</option>{options(transmissions, existing?.transmission)}</select></label>
        <label>Fuel Type<select name="fuelType" required defaultValue={existing?.fuelType || ''}><option value="">Select fuel type</option>{options(fuels, existing?.fuelType)}</select></label>
        <label>Seating Capacity<input name="seats" type="number" required min={1} max={20} defaultValue={existing?.seats} /></label>
      </div>
      <label>Location<input name="location" maxLength={120} required placeholder="e.g. Bengaluru" defaultValue={existing?.location} /></label>
      <label>Description<textarea name="description" maxLength={3000} required rows={4} placeholder="Describe the car and its features" defaultValue={existing?.description} /></label>
      {error && <Notice error>{error}</Notice>}
      {notice && <Notice>{notice}</Notice>}
      <div className="actions">
        <button className="button secondary" value="save" disabled={busy}>{busy ? 'Saving…' : existing ? 'Save changes' : 'Save inactive car'}</button>
        {vehicle?.status !== 'ACTIVE' && <button className="button" value="publish" disabled={busy}>Save and list car</button>}
      </div>
      {remove !== undefined && <Confirm title="Remove this photo?" onCancel={() => setRemove(undefined)} onConfirm={() => imageAction(remove, 'delete')}>
        The photo will be removed from the listing.
      </Confirm>}
    </form>
  </section>
}
