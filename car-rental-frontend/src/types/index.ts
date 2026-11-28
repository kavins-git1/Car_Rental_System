export type Role = 'CUSTOMER' | 'ADMIN' | 'DEVELOPER'
export type AccountStatus = 'ACTIVE' | 'BLOCKED'
export type CarStatus = 'ACTIVE' | 'INACTIVE' | 'MAINTENANCE' | 'ARCHIVED'
export type BookingStatus = 'PENDING' | 'CONFIRMED' | 'COMPLETED' | 'CANCELLED' | 'REJECTED'
export type PaymentStatus = 'CREATED' | 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED'
export interface User { id: number; name: string; email: string; role: Role; status: AccountStatus }
export interface Session { accessToken: string; user: User }
export interface Page<T> { items: T[]; total: number; page: number; size: number }
export interface Photo { id: number; url: string; primaryImage: boolean }
export interface CarInput {
  brand: string
  model: string
  manufactureYear: number
  dailyPrice: number
  category: string
  transmission: string
  fuelType: string
  seats: number
  location: string
  description: string
}
export interface Car extends CarInput { id: number; images: Photo[]; status: CarStatus }
export interface Availability { available: boolean; days: number; total: number; currency: string }
export interface Booking {
  id: number; customerId: number; customerName: string; status: BookingStatus
  car: Pick<Car, 'id' | 'brand' | 'model' | 'manufactureYear' | 'category' | 'location'> & { image?: string }
  pickupDate: string; returnDate: string; pickupLocation: string; returnLocation: string
  dailyPrice: number; total: number; currency: string; expiresAt: string; createdAt: string; cancellable: boolean
  payment: { id: number; status: PaymentStatus; refundRequired: boolean; refundStatus?: string }
}
export interface Payment {
  id: number; bookingId: number; amount: number; currency: string; status: PaymentStatus
  orderId?: string; paymentId?: string; method?: string; refundId?: string; refundStatus?: string
  refundRequired: boolean; paidAt?: string
}
export interface Dashboard {
  totalCars: number; activeCars: number; totalBookings: number; pendingBookings: number
  confirmedBookings: number; completedBookings: number; cancelledBookings: number; rejectedBookings: number
  revenue: number; monthlyRevenue: { month: string; amount: number }[]; recentBookings: Booking[]
}
