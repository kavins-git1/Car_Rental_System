export interface CheckoutOrder { key: string; orderId: string; amount: number; currency: string }
interface CheckoutResult { razorpay_payment_id: string; razorpay_order_id: string; razorpay_signature: string }
interface Options {
  key: string
  order_id: string
  amount: number
  currency: string
  name: string
  description: string
  handler: (result: CheckoutResult) => void
  modal: { ondismiss: () => void }
  theme: { color: string }
}
declare global {
  interface Window {
    Razorpay?: new (options: Options) => { open(): void; on(event: string, listener: () => void): void }
  }
}
let loading: Promise<void> | undefined
function loadCheckout() {
  if (window.Razorpay) return Promise.resolve()
  loading ??= new Promise<void>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://checkout.razorpay.com/v1/checkout.js'
    script.async = true
    const timer = window.setTimeout(() => fail(), 15000)
    function fail() {
      window.clearTimeout(timer)
      script.remove()
      reject(new Error('Checkout could not load. Check your connection and try again.'))
    }
    script.onload = () => { window.clearTimeout(timer); if (window.Razorpay) resolve(); else fail() }
    script.onerror = fail
    document.head.append(script)
  }).catch((error: unknown) => { loading = undefined; throw error })
  return loading
}

export async function checkout(order: CheckoutOrder, description: string, onResult: (result: CheckoutResult) => void,
  onDismiss: () => void, onFailure: () => void) {
  await loadCheckout()
  if (!window.Razorpay || !order.key.startsWith('rzp_test_')) throw new Error('Test checkout is unavailable.')
  const widget = new window.Razorpay({
    key: order.key, order_id: order.orderId, amount: order.amount, currency: order.currency,
    name: 'CarRental', description, handler: onResult, modal: { ondismiss: onDismiss }, theme: { color: '#2861e9' },
  })
  widget.on('payment.failed', onFailure)
  widget.open()
}
