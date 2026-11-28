import { useState, type FormEvent } from 'react'
import { Search, SlidersHorizontal } from 'lucide-react'
import { useSearchParams } from 'react-router-dom'
import { CarCard } from '../../components/customer/CarCard'
import { Empty, Loading, Notice, Pagination } from '../../components/common/UI'
import { Footer } from '../../components/layout/Shell'
import { useQuery } from '../../hooks/useQuery'
import type { Car, Page } from '../../types'
import { categories, fuels, transmissions } from '../../utils/format'

const sortOptions = [
  ['recent', 'Recently added'], ['price-asc', 'Price, low to high'], ['price-desc', 'Price, high to low'], ['year', 'Newest model year'],
]
const filterKeys = ['category', 'transmission', 'fuelType', 'seats', 'minPrice', 'maxPrice']

export default function Cars() {
  const [params, setParams] = useSearchParams()
  const [filtersOpen, setFiltersOpen] = useState(filterKeys.some((key) => params.has(key)))
  const query = useQuery<Page<Car>>('/cars?' + params.toString())
  const hasDates = params.has('pickupDate') && params.has('returnDate')
  const dates = new URLSearchParams()
  if (hasDates) for (const key of ['pickupDate', 'returnDate']) dates.set(key, params.get(key) || '')

  function update(changes: Record<string, string>, resetPage = true) {
    const next = new URLSearchParams(params)
    if (resetPage) next.delete('page')
    for (const [key, value] of Object.entries(changes)) {
      if (value) next.set(key, value)
      else next.delete(key)
    }
    setParams(next)
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = Object.fromEntries(new FormData(event.currentTarget))
    update(Object.fromEntries(Object.entries(fields).map(([name, value]) => [name, String(value).trim()])))
  }

  return <>
    <section className="catalog-intro">
      <h1>Available Cars</h1>
      <p>Browse our selection of vehicles for your next adventure.</p>
      <form className="catalog-search" key={'search-' + (params.get('q') || '')} onSubmit={submit}>
        <button type="submit" className="icon-button" aria-label="Search"><Search size={21} /></button>
        <input name="q" defaultValue={params.get('q') || ''} aria-label="Search by make, model, or features"
          placeholder="Search by make, model, or features" maxLength={100} />
        <button type="button" className={'icon-button ' + (filtersOpen ? 'selected' : '')} aria-label="Toggle filters"
          aria-expanded={filtersOpen} aria-controls="catalog-filters" onClick={() => setFiltersOpen((open) => !open)}><SlidersHorizontal size={22} /></button>
      </form>
      {filtersOpen && <form id="catalog-filters" className="catalog-filters" onSubmit={submit} key={'filters-' + params.toString()}>
        <label>Category<select name="category" defaultValue={params.get('category') || ''}><option value="">Any</option>{categories.map((value) => <option key={value}>{value}</option>)}</select></label>
        <label>Transmission<select name="transmission" defaultValue={params.get('transmission') || ''}><option value="">Any</option>{transmissions.map((value) => <option key={value}>{value}</option>)}</select></label>
        <label>Fuel type<select name="fuelType" defaultValue={params.get('fuelType') || ''}><option value="">Any</option>{fuels.map((value) => <option key={value}>{value}</option>)}</select></label>
        <label>Minimum seats<input name="seats" type="number" min={1} max={20} defaultValue={params.get('seats') || ''} /></label>
        <label>Min price (₹)<input name="minPrice" type="number" min={0} defaultValue={params.get('minPrice') || ''} /></label>
        <label>Max price (₹)<input name="maxPrice" type="number" min={0} defaultValue={params.get('maxPrice') || ''} /></label>
        <button className="button">Apply filters</button>
        <button className="button secondary" type="button" onClick={() => update(Object.fromEntries(filterKeys.map((key) => [key, ''])))}>Reset filters</button>
      </form>}
    </section>
    <section className="content section catalog-results" aria-label="Car results">
      <div className="heading-row results-head">
        <div>{query.data ? <p>Showing {query.data.items.length} of {query.data.total} cars</p> : <p>Search results</p>}
          {(hasDates || params.has('location')) && <button className="text-button" onClick={() => update({ pickupDate: '', returnDate: '', location: '' })}>
            Clear {params.has('location') && hasDates ? 'location and dates' : hasDates ? 'rental dates' : params.get('location')}
          </button>}</div>
        <label className="sort">Sort by <select value={params.get('sort') || 'recent'} onChange={(event) => update({ sort: event.target.value })}>
          {sortOptions.map(([value, title]) => <option value={value} key={value}>{title}</option>)}
        </select></label>
      </div>
      {query.loading && <Loading count={6} />}
      {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
      {query.data && (query.data.items.length
        ? <div className="car-grid">{query.data.items.map((car) => <CarCard key={car.id} car={car} dates={dates} />)}</div>
        : <Empty title="No cars match your search"><button className="button secondary" onClick={() => setParams({})}>Clear search</button></Empty>)}
      {query.data && <Pagination {...query.data} onPage={(page) => update({ page: String(page) }, false)} />}
    </section>
    <Footer />
  </>
}
