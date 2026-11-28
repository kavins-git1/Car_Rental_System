import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import { AlertCircle, CarFront, ChevronLeft, ChevronRight, X } from 'lucide-react'
import { label } from '../../utils/format'

export function Notice({ children, error = false }: { children: ReactNode; error?: boolean }) {
  return <div className={'notice ' + (error ? 'notice-error' : '')} role={error ? 'alert' : 'status'}>
    {error && <AlertCircle size={18} />}{children}
  </div>
}
export function Empty({ title, children }: { title: string; children?: ReactNode }) {
  return <div className="empty"><CarFront size={30} /><h2>{title}</h2>{children}</div>
}
export function Loading({ count = 1 }: { count?: number }) {
  return <div className={count > 1 ? 'car-grid' : ''} role="status" aria-label="Loading">
    {Array.from({ length: count }, (_, i) => <div className="skeleton" key={i} />)}
  </div>
}
export function Status({ value }: { value: string }) {
  return <span className={'pill pill-' + value.toLowerCase()}>{label(value)}</span>
}
export function Photo({ src, alt, className = '' }: { src?: string; alt: string; className?: string }) {
  const [failed, setFailed] = useState<string>()
  return src && failed !== src
    ? <img className={className} src={src} alt={alt} onError={() => setFailed(src)} />
    : <div className={'photo-fallback ' + className} role="img" aria-label={alt + ' · photo unavailable'}><CarFront /></div>
}
export function Pagination({ page, total, size, onPage }: { page: number; total: number; size: number; onPage: (page: number) => void }) {
  const pages = Math.ceil(total / size)
  if (pages < 2) return null
  return <nav className="pagination" aria-label="Pagination">
    <button type="button" className="button secondary" disabled={page <= 0} onClick={() => onPage(page - 1)} aria-label="Previous page"><ChevronLeft size={19} /></button>
    <span>Page {page + 1} of {pages}</span>
    <button type="button" className="button secondary" disabled={page + 1 >= pages} onClick={() => onPage(page + 1)} aria-label="Next page"><ChevronRight size={19} /></button>
  </nav>
}
export function Confirm({ title, children, onCancel, onConfirm }: { title: string; children: ReactNode; onCancel: () => void; onConfirm: () => void }) {
  const ref = useRef<HTMLDialogElement>(null)
  const heading = useId()
  useEffect(() => { const dialog = ref.current; dialog?.showModal(); return () => dialog?.close() }, [])
  return <dialog className="confirm" ref={ref} aria-labelledby={heading} onCancel={onCancel}>
    <div className="heading-row"><h2 id={heading}>{title}</h2><button className="icon-button" onClick={onCancel} aria-label="Close dialog"><X /></button></div>
    <p>{children}</p>
    <div className="actions"><button className="button secondary" onClick={onCancel}>Go back</button>
      <button className="button danger" onClick={onConfirm}>Confirm</button></div>
  </dialog>
}
