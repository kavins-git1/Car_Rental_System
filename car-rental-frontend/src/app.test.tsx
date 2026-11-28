import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { Provider } from 'react-redux'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { store } from './redux/store'
import { setSession } from './redux/slices/auth'
import { api, authenticate } from './services/api'
import { Guard } from './routes/Guard'
import Login from './pages/Login'
import Register from './pages/Register'
import Cars from './pages/Cars'
import CarDetails from './pages/CarDetails'
import Dashboard from './pages/admin/Dashboard'
import Payment from './pages/Payment'
import type { Booking, Car, Session } from './types'

vi.mock('./services/api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./services/api')>()
  return { ...original, api: { get: vi.fn(), post: vi.fn() }, authenticate: vi.fn() }
})

const session: Session = {
  accessToken: 'test-token',
  user: { id: 3, name: 'Test Customer', email: 'person@example.com', role: 'CUSTOMER', status: 'ACTIVE' },
}

const car: Car = {
  id: 15, brand: 'BMW', model: 'M4 Competition', manufactureYear: 2024, dailyPrice: 5_000,
  category: 'Coupe', seats: 4, transmission: 'Automatic', fuelType: 'Petrol',
  location: 'Bengaluru', description: 'A four-seat sport coupe.', status: 'ACTIVE', images: [],
}

const booking: Booking = {
  id: 20, customerId: 3, customerName: session.user.name, car, status: 'PENDING',
  pickupDate: '2099-01-20', returnDate: '2099-01-22', pickupLocation: car.location,
  returnLocation: car.location, dailyPrice: car.dailyPrice, total: 10_000, currency: 'INR',
  expiresAt: '2099-01-20T12:00:00Z', createdAt: '2099-01-19T08:00:00Z',
  payment: { id: 25, status: 'CREATED', refundRequired: false }, cancellable: true,
}

function mount(path: string, children: React.ReactNode) {
  return render(<Provider store={store}><MemoryRouter initialEntries={[path]}><Routes>{children}</Routes></MemoryRouter></Provider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  store.dispatch(setSession(null))
})

afterEach(cleanup)

describe('account forms', () => {
  it('validates registration before submitting', async () => {
    mount('/register', <Route path="/register" element={<Register />} />)
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), 'person@example.com')
    await user.type(screen.getByLabelText('Password'), 'too-short')
    await user.click(screen.getByRole('button', { name: 'Sign up' }))
    expect(await screen.findByText('Use at least 12 characters')).toBeTruthy()
    expect(authenticate).not.toHaveBeenCalled()
  })

  it('submits valid login credentials and follows the destination', async () => {
    vi.mocked(authenticate).mockResolvedValue(session.user)
    mount('/login', <><Route path="/login" element={<Login />} /><Route path="/" element={<h2>Customer home</h2>} /></>)
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), session.user.email)
    await user.type(screen.getByLabelText('Password'), 'customer-passphrase')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('heading', { name: 'Customer home' })).toBeTruthy()
    expect(authenticate).toHaveBeenCalledWith('login', { email: session.user.email, password: 'customer-passphrase' })
  })
})

describe('rental workflows', () => {
  it('renders the catalog and sends filters and sorting to the API', async () => {
    vi.mocked(api.get).mockResolvedValue({ data: { items: [car], total: 1, page: 0, size: 9 } })
    mount('/cars', <Route path="/cars" element={<Cars />} />)
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'BMW M4 Competition' })).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Toggle filters' }))
    await user.selectOptions(screen.getByLabelText('Category'), 'Coupe')
    await user.click(screen.getByRole('button', { name: 'Apply filters' }))
    await waitFor(() => expect(api.get).toHaveBeenCalledWith('/cars?category=Coupe', expect.anything()))
    await user.selectOptions(await screen.findByLabelText('Sort by'), 'price-asc')
    await waitFor(() => expect(api.get).toHaveBeenCalledWith('/cars?category=Coupe&sort=price-asc', expect.anything()))
  })

  it('checks dates, creates a reservation, and navigates to payment', async () => {
    store.dispatch(setSession(session))
    vi.mocked(api.get).mockImplementation(async (path) => ({ data: path.includes('/availability')
      ? { available: true, days: 2, total: 10000, currency: 'INR' } : car }))
    vi.mocked(api.post).mockResolvedValue({ data: booking })
    mount('/cars/15', <><Route path="/cars/:id" element={<CarDetails />} /><Route path="/payment/:id" element={<h2>Payment page</h2>} /></>)
    fireEvent.change(await screen.findByLabelText('Pickup Date'), { target: { value: booking.pickupDate } })
    fireEvent.change(screen.getByLabelText('Return Date'), { target: { value: booking.returnDate } })
    const user = userEvent.setup()
    await user.click(screen.getByRole('button', { name: 'Check availability' }))
    expect(await screen.findByText('2 rental days')).toBeTruthy()
    await user.click(screen.getByRole('button', { name: 'Book Now' }))
    expect(await screen.findByRole('heading', { name: 'Payment page' })).toBeTruthy()
    expect(api.post).toHaveBeenCalledWith('/bookings', {
      carId: car.id, pickupDate: booking.pickupDate, returnDate: booking.returnDate,
    })
  })

  it('restricts admin routes by role', async () => {
    store.dispatch(setSession(session))
    mount('/admin', <Route element={<Guard role="ADMIN" />}><Route path="/admin" element={<h2>Admin reports</h2>} /></Route>)
    expect(screen.getByRole('heading', { name: 'This page requires a different account role' })).toBeTruthy()
    act(() => { store.dispatch(setSession({ ...session, user: { ...session.user, role: 'ADMIN' } })) })
    expect(await screen.findByRole('heading', { name: 'Admin reports' })).toBeTruthy()
  })

  it('renders the admin dashboard from the reporting API', async () => {
    vi.mocked(api.get).mockResolvedValue({ data: {
      totalCars: 4, activeCars: 3, totalBookings: 1, pendingBookings: 0, confirmedBookings: 1,
      completedBookings: 0, cancelledBookings: 0, rejectedBookings: 0,
      revenue: 10000, monthlyRevenue: [{ month: '2026-11', amount: 10000 }], recentBookings: [booking],
    } })
    mount('/admin', <Route path="/admin" element={<Dashboard />} />)
    expect(await screen.findByRole('heading', { name: 'Monthly Revenue' })).toBeTruthy()
    expect(screen.getByRole('heading', { name: 'Recent Bookings' })).toBeTruthy()
    expect(screen.getByText('Active Cars')).toBeTruthy()
  })

  it('offers retry for failed payments and displays confirmation from backend state', async () => {
    vi.mocked(api.get).mockResolvedValueOnce({ data: { ...booking, payment: { ...booking.payment, status: 'FAILED' } } })
    const routes = <Route path="/payment/:id" element={<Payment />} />
    const failed = mount('/payment/20', routes)
    expect(await screen.findByRole('button', { name: 'Retry test payment' })).toBeTruthy()
    failed.unmount()
    vi.mocked(api.get).mockResolvedValueOnce({ data: { ...booking, status: 'CONFIRMED', payment: { ...booking.payment, status: 'PAID' } } })
    mount('/payment/20', routes)
    expect(await screen.findByRole('heading', { name: 'Booking confirmed' })).toBeTruthy()
    expect(screen.queryByRole('button', { name: /test payment/i })).toBeNull()
  })
})
