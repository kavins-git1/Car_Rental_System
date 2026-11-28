import { useSelector } from 'react-redux'
import { CarFront, ClipboardList, CreditCard, LayoutDashboard, PlusSquare, Users } from 'lucide-react'
import { NavLink, Outlet } from 'react-router-dom'
import type { RootState } from '../../redux/store'

const links = [
  { to: '/admin', text: 'Dashboard', icon: LayoutDashboard },
  { to: '/admin/cars/new', text: 'Add Car', icon: PlusSquare },
  { to: '/admin/cars', text: 'Manage Cars', icon: CarFront },
  { to: '/admin/bookings', text: 'Manage Bookings', icon: ClipboardList },
  { to: '/admin/customers', text: 'Customers', icon: Users },
  { to: '/admin/payments', text: 'Payments', icon: CreditCard },
]

export function AdminLayout() {
  const user = useSelector((state: RootState) => state.auth.session?.user)
  const initials = user?.name.trim().split(/\s+/).slice(0, 2).map((name) => name[0]?.toUpperCase()).join('')
  return <div className="admin-layout">
    <aside className="admin-sidebar">
      <div className="admin-profile"><div aria-hidden="true" className="avatar">{initials}</div><strong>{user?.name}</strong></div>
      <nav aria-label="Admin navigation">
        {links.map(({ to, text, icon: Icon }) => <NavLink key={to} to={to} end={to === '/admin' || to === '/admin/cars'}>
          <Icon size={20} />{text}
        </NavLink>)}
      </nav>
    </aside>
    <div className="admin-content"><Outlet /></div>
  </div>
}

export function AdminHeading({ title, description }: { title: string; description: string }) {
  return <div className="admin-heading"><h1>{title}</h1><p>{description}</p></div>
}
