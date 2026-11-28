import { useSelector } from 'react-redux'
import { Link, Navigate, Outlet, useLocation } from 'react-router-dom'
import { Empty, Loading } from '../components/common/UI'
import type { RootState } from '../redux/store'
import type { Role } from '../types'

export function Guard({ role }: { role: Role }) {
  const { session, ready } = useSelector((state: RootState) => state.auth)
  const { pathname, search, hash } = useLocation()
  if (!ready) return <div className="content section"><Loading /></div>
  if (!session) return <Navigate to="/login" replace state={{ from: pathname + search + hash }} />
  if (session.user.role !== role) return <div className="content section"><Empty title="This page requires a different account role">
    <Link className="button secondary" to="/">Return home</Link>
  </Empty></div>
  return <Outlet />
}
