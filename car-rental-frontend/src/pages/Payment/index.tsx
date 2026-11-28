import { useEffect, useState } from 'react'
import { Check, Clock3, CreditCard } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { Loading, Notice, Status } from '../../components/common/UI'
import { useQuery } from '../../hooks/useQuery'
import { api, message } from '../../services/api'
import { checkout, type CheckoutOrder } from '../../services/razorpay'
import type { Booking } from '../../types'
import { carName, dateLabel, money } from '../../utils/format'

export default function Payment() {
  const { id } = useParams()
  const query = useQuery<Booking>('/bookings/' + id)
  const [busy, setBusy] = useState(false)
  const [outcome, setOutcome] = useState<{ text: string; error?: boolean }>()
  const [checking, setChecking] = useState(false)
  const booking = query.data
  const reload = query.reload
  const paid = booking?.payment.status === 'PAID'
  const payable = booking?.status === 'PENDING' && new Date(booking.expiresAt).getTime() > Date.now()
  const confirmed = paid && (booking?.status === 'CONFIRMED' || booking?.status === 'COMPLETED')
  const verifying = checking && payable && booking?.payment.status !== 'FAILED'
  const watchRefund = booking?.payment.refundRequired && booking.payment.refundStatus !== 'failed'

  useEffect(() => {
    if (!payable && !watchRefund) return
    const timer = window.setInterval(reload, 6000)
    return () => window.clearInterval(timer)
  }, [payable, watchRefund, reload])

  async function pay() {
    setBusy(true)
    setChecking(false)
    setOutcome(undefined)
    try {
      const { data } = await api.post<CheckoutOrder>('/payments/create-order', { bookingId: Number(id) })
      await checkout(data, 'Booking #' + id, async (result) => {
        setChecking(true)
        try {
          await api.post('/payments/verify', {
            bookingId: Number(id), orderId: result.razorpay_order_id,
            paymentId: result.razorpay_payment_id, signature: result.razorpay_signature,
          })
          setOutcome({ text: 'Payment submitted. We’re checking the gateway status.' })
        } catch {
          setOutcome({ text: 'Checkout returned a payment. We’re checking its status with Razorpay.' })
        } finally { setBusy(false); reload() }
      }, () => {
        setBusy(false)
        setOutcome((previous) => previous?.error ? previous : { text: 'Checkout closed. You can retry while your booking is held.' })
        reload()
      }, () => {
        setOutcome({ text: 'The payment attempt failed. Try again in checkout or close it to return here.', error: true })
        reload()
      })
    } catch (ex) { setOutcome({ text: message(ex), error: true }); setBusy(false) }
  }

  return <div className="auth-wrap"><section className="panel auth-card payment-card">
    {query.loading && <Loading />}
    {query.error && <Notice error>{query.error} <button className="text-button" onClick={reload}>Try again</button></Notice>}
    {booking && <>
      <div className="payment-icon">{confirmed ? <Check /> : verifying || !payable ? <Clock3 /> : <CreditCard />}</div>
      <h1>{confirmed ? 'Booking confirmed' : booking.payment.status === 'REFUNDED' ? 'Payment refunded'
        : booking.payment.refundStatus === 'failed' ? 'Refund needs review' : watchRefund ? 'Refund in progress'
        : booking.status === 'CANCELLED' ? 'Booking cancelled' : booking.status === 'REJECTED' ? 'Booking rejected'
        : !payable ? 'Reservation hold expired'
        : verifying ? 'Verifying payment' : 'Complete your booking'}</h1>
      <p className="muted">Booking #{id} · {carName(booking.car)}</p>
      <p>{dateLabel(booking.pickupDate)} – {dateLabel(booking.returnDate)}</p>
      <div className="payment-total"><strong>{money(booking.total, booking.currency)}</strong><Status value={booking.payment.status} /></div>
      {outcome && !confirmed && !booking.payment.refundRequired && booking.payment.status !== 'REFUNDED'
        && <Notice error={outcome.error}>{outcome.text}</Notice>}
      {booking.payment.refundStatus === 'failed' && <Notice error>Razorpay reported a failed refund. Contact the rental company with your booking number.</Notice>}
      {payable && !verifying && <button className="button" onClick={pay} disabled={busy}>
        {busy ? 'Opening checkout…' : booking.payment.status === 'FAILED' ? 'Retry test payment' : 'Pay with Razorpay · Test mode'}
      </button>}
      {(verifying || watchRefund) && <button className="button secondary" onClick={reload}>Refresh payment status</button>}
      <Link className="text-link" to={'/my-bookings/' + id}>View booking details</Link>
    </>}
  </section></div>
}
