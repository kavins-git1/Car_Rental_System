import { lazy, Suspense, useEffect } from 'react'
import { Link, Route, Routes, useLocation } from 'react-router-dom'
import { Shell } from './components/layout/Shell'
import { AdminLayout } from './components/admin/AdminLayout'
import { Empty, Loading } from './components/common/UI'
import { Guard } from './routes/Guard'
import Home from './pages/Home'
import Cars from './pages/Cars'
import CarDetails from './pages/CarDetails'
import MyBookings, { MyBookingDetails } from './pages/MyBookings'
import { refresh } from './services/api'

const Login = lazy(() => import('./pages/Login'))
const Register = lazy(() => import('./pages/Register'))
const Payment = lazy(() => import('./pages/Payment'))
const Dashboard = lazy(() => import('./pages/admin/Dashboard'))
const ManageCars = lazy(() => import('./pages/admin/ManageCars'))
const AddCar = lazy(() => import('./pages/admin/AddCar'))
const ExistingCar = lazy(() => import('./pages/admin/AddCar').then((module) => ({ default: module.ExistingCar })))
const ManageBookings = lazy(() => import('./pages/admin/ManageBookings'))
const AdminBooking = lazy(() => import('./pages/admin/ManageBookings').then((module) => ({ default: module.AdminBookingDetails })))
const ManageCustomers = lazy(() => import('./pages/admin/ManageCustomers'))
const CustomerHistory = lazy(() => import('./pages/admin/ManageCustomers').then((module) => ({ default: module.CustomerHistory })))
const ManagePayments = lazy(() => import('./pages/admin/ManagePayments'))

export default function App() {
  const { pathname, hash } = useLocation()
  useEffect(() => { void refresh() }, [])
  useEffect(() => { if (!hash) window.scrollTo(0, 0) }, [pathname, hash])

  return <Suspense fallback={<div className="content section"><Loading /></div>}><Routes>
    <Route element={<Shell />}>
      <Route index element={<Home />} />
      <Route path="cars" element={<Cars />} /><Route path="cars/:id" element={<CarDetails />} />
      <Route path="login" element={<Login />} /><Route path="register" element={<Register />} />
      <Route element={<Guard role="CUSTOMER" />}>
        <Route path="my-bookings" element={<MyBookings />} /><Route path="my-bookings/:id" element={<MyBookingDetails />} />
        <Route path="payment/:id" element={<Payment />} />
      </Route>
      <Route element={<Guard role="ADMIN" />}>
        <Route path="admin" element={<AdminLayout />}>
          <Route index element={<Dashboard />} />
          <Route path="cars" element={<ManageCars />} /><Route path="cars/new" element={<AddCar />} />
          <Route path="cars/:id" element={<ExistingCar />} /><Route path="cars/:id/edit" element={<ExistingCar edit />} />
          <Route path="bookings" element={<ManageBookings />} /><Route path="bookings/:id" element={<AdminBooking />} />
          <Route path="customers" element={<ManageCustomers />} /><Route path="customers/:id" element={<CustomerHistory />} />
          <Route path="payments" element={<ManagePayments />} />
        </Route>
      </Route>
      <Route path="*" element={<div className="content section"><Empty title="Page not found"><Link className="button" to="/">Return home</Link></Empty></div>} />
    </Route>
  </Routes></Suspense>
}
