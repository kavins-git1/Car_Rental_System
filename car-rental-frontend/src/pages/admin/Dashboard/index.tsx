import { CalendarDays, CarFront, ClipboardList, ShieldCheck } from 'lucide-react'
import { Link } from 'react-router-dom'
import { AdminHeading } from '../../../components/admin/AdminLayout'
import { Empty, Loading, Notice, Status } from '../../../components/common/UI'
import { useQuery } from '../../../hooks/useQuery'
import type { Dashboard as Data } from '../../../types'
import { carName, dateLabel, money } from '../../../utils/format'

export default function Dashboard() {
  const query = useQuery<Data>('/admin/dashboard')
  const data = query.data
  const metrics = data ? [
    ['Total Cars', data.totalCars, CarFront], ['Active Cars', data.activeCars, CarFront],
    ['Total Bookings', data.totalBookings, ClipboardList], ['Pending Bookings', data.pendingBookings, CalendarDays],
    ['Confirmed Bookings', data.confirmedBookings, ShieldCheck], ['Completed Bookings', data.completedBookings, ClipboardList],
    ['Cancelled Bookings', data.cancelledBookings, CalendarDays], ['Rejected Bookings', data.rejectedBookings, CalendarDays],
  ] as const : []
  const max = Math.max(1, ...(data?.monthlyRevenue.map((month) => month.amount) || []))
  return <section>
    <AdminHeading title="Admin Dashboard" description="Monitor your fleet, bookings, and rental revenue." />
    {query.loading && <Loading count={3} />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={query.reload}>Try again</button></Notice>}
    {data && <>
      <div className="metric-grid">{metrics.map(([title, value, Icon]) => <div key={title} className="metric panel">
        <div><span>{title}</span><strong>{value}</strong></div><div className="metric-icon"><Icon size={22} /></div>
      </div>)}</div>
      <div className="dashboard-grid">
        <article className="panel admin-panel">
          <div className="heading-row"><h2>Recent Bookings</h2><Link className="text-link" to="/admin/bookings">View all</Link></div>
          <p className="muted">Latest customer bookings</p>
          {data.recentBookings.length ? <ul className="recent">{data.recentBookings.map((booking) => <li key={booking.id}>
            <Link to={'/admin/bookings/' + booking.id}><div className="metric-icon"><ClipboardList size={19} /></div>
              <div><strong>{carName(booking.car)}</strong><small>{dateLabel(booking.createdAt)}</small></div>
              <span>{money(booking.total)}</span><Status value={booking.status} />
            </Link></li>)}</ul> : <Empty title="No bookings yet" />}
        </article>
        <article className="panel admin-panel revenue">
          <h2>Monthly Revenue</h2><p className="muted">Captured payments with no refund pending</p>
          <strong className="revenue-total">{money(data.revenue)}</strong>
          <div className="chart" aria-label="Revenue over the past six months">
            {data.monthlyRevenue.map(({ month, amount }) => {
              const title = new Date(month + '-01T00:00:00').toLocaleString('en', { month: 'short' })
              return <div className="chart-column" key={month} aria-label={title + ' ' + money(amount)} title={title + ' · ' + money(amount)}>
                <div><span style={{ height: Math.max(2, amount / max * 100) + '%' }} /></div><small>{title}</small>
              </div>
            })}
          </div>
        </article>
      </div>
    </>}
  </section>
}
