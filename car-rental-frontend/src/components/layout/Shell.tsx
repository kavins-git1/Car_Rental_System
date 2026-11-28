import { useState, type FormEvent } from 'react'
import { useSelector } from 'react-redux'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { CarFront, Menu, Search, X } from 'lucide-react'
import type { RootState } from '../../redux/store'
import { message, signOut, url } from '../../services/api'
import { Notice } from '../common/UI'

export function Brand() {
  return <Link to="/" className="brand" aria-label="CarRental home"><span><CarFront size={26} strokeWidth={2.3} /></span>CarRental</Link>
}

export function Shell() {
  const session = useSelector((state: RootState) => state.auth.session)
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  function search(event: FormEvent) {
    event.preventDefault()
    setOpen(false)
    navigate(url('/cars', { q: query.trim() }))
  }

  async function logout() {
    setBusy(true)
    try { await signOut(); setOpen(false); navigate('/') }
    catch (ex) { setError(message(ex)) }
    finally { setBusy(false) }
  }

  return <>
    <a className="skip" href="#main">Skip to content</a>
    <header className="site-header">
      <div className="wide header-inner">
        <Brand />
        <button className="icon-button menu-toggle" aria-label={open ? 'Close menu' : 'Open menu'} aria-expanded={open}
          onClick={() => setOpen((value) => !value)}>{open ? <X /> : <Menu />}</button>
        <div className={'header-menu ' + (open ? 'menu-open' : '')}>
          <nav aria-label="Main navigation" onClick={() => setOpen(false)}>
            <NavLink to="/" end>Home</NavLink><NavLink to="/cars">Cars</NavLink>
            <Link to="/#about">About</Link>
            {session?.user.role === 'CUSTOMER' && <NavLink to="/my-bookings">My bookings</NavLink>}
          </nav>
          <form className="nav-search" onSubmit={search}>
            <input aria-label="Search cars" placeholder="Search cars" value={query} onChange={(event) => setQuery(event.target.value)} />
            <button className="icon-button" aria-label="Submit search"><Search size={18} /></button>
          </form>
          <div className="header-actions">
            {session?.user.role === 'ADMIN' && <Link to="/admin" onClick={() => setOpen(false)}>Dashboard</Link>}
            {!session && <Link to="/login" onClick={() => setOpen(false)}>Sign in</Link>}
            {session ? <button className="button secondary" onClick={logout} disabled={busy}>Sign out</button>
              : <Link className="button" to="/register" onClick={() => setOpen(false)}>Sign up</Link>}
          </div>
        </div>
      </div>
    </header>
    {error && <div className="wide"><Notice error>{error}</Notice></div>}
    <main id="main"><Outlet /></main>
  </>
}

export function Footer() {
  return <footer><div className="wide footer-inner"><Brand /><nav aria-label="Footer"><Link to="/cars">Browse cars</Link>
    <Link to="/login">Sign in</Link></nav>
    <small>© {new Date().getFullYear()} CarRental</small></div></footer>
}
