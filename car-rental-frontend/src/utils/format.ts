export const money = (value: number, currency = 'INR') => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency, maximumFractionDigits: 2, minimumFractionDigits: 0,
}).format(value)

export function dateLabel(value: string) {
  const date = new Date(value.length === 10 ? value + 'T00:00:00' : value)
  return new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }).format(date)
}
export const today = () => new Intl.DateTimeFormat('sv-SE', {
  timeZone: import.meta.env.VITE_RENTAL_TIME_ZONE || 'Asia/Kolkata',
}).format(new Date())
export const carName = (car: { brand: string; model: string }) => car.brand + ' ' + car.model
export const label = (value: string) => value.charAt(0).toUpperCase() + value.slice(1).toLowerCase().replaceAll('_', ' ')
export const categories = ['Economy', 'Sedan', 'SUV', 'Coupe', 'Luxury', 'Hatchback', 'Convertible', 'Van', 'Other']
export const transmissions = ['Automatic', 'Manual']
export const fuels = ['Petrol', 'Diesel', 'Electric', 'Hybrid', 'CNG']
