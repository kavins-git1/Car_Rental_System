import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { authenticate, message } from '../../services/api'
import { Notice } from './UI'

const loginSchema = z.object({ email: z.email('Enter a valid email address'), password: z.string().min(1, 'Enter your password').max(72) })
const registerSchema = loginSchema.extend({
  name: z.string().trim().min(1, 'Enter your name').max(100),
  password: z.string().min(12, 'Use at least 12 characters').refine((value) => new TextEncoder().encode(value).length <= 72, 'Use at most 72 UTF-8 bytes'),
})
type FormValues = { name?: string; email: string; password: string }

export function AuthForm({ mode }: { mode: 'login' | 'register' }) {
  const navigate = useNavigate()
  const location = useLocation()
  const [error, setError] = useState('')
  const registering = mode === 'register'
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<FormValues>({
    resolver: zodResolver(registering ? registerSchema : loginSchema),
  })
  const previous = location.state?.from
  const from = typeof previous === 'string' && previous.startsWith('/') && !previous.startsWith('//')
    && !previous.includes('\\') ? previous : undefined

  async function submit(data: FormValues) {
    setError('')
    try {
      const user = await authenticate(mode, data)
      const destination = user.role === 'ADMIN' ? '/admin' : '/'
      navigate(from || destination, { replace: true })
    } catch (ex) { setError(message(ex)) }
  }

  return <div className="auth-wrap"><section className="panel auth-card">
    <h1>{registering ? 'Create your account' : 'Welcome back'}</h1>
    <p className="muted">{registering ? 'Book a car and manage your rentals.' : 'Sign in to manage your CarRental account.'}</p>
    <form onSubmit={handleSubmit(submit)} noValidate>
      {registering && <label>Full name<input autoComplete="name" aria-invalid={!!errors.name} {...register('name')} />
        {errors.name && <span className="field-error">{errors.name.message}</span>}</label>}
      <label>Email<input type="email" autoComplete="email" aria-invalid={!!errors.email} {...register('email')} />
        {errors.email && <span className="field-error">{errors.email.message}</span>}</label>
      <label>Password<input type="password" autoComplete={registering ? 'new-password' : 'current-password'}
        aria-invalid={!!errors.password} {...register('password')} />
        {errors.password && <span className="field-error">{errors.password.message}</span>}</label>
      {error && <Notice error>{error}</Notice>}
      <button className="button" disabled={isSubmitting}>{isSubmitting ? 'Please wait…' : registering ? 'Sign up' : 'Sign in'}</button>
    </form>
    <p>{registering ? 'Already registered?' : 'New to CarRental?'} <Link className="text-link"
      to={registering ? '/login' : '/register'} state={{ from }}>{registering ? 'Sign in' : 'Create an account'}</Link></p>
  </section></div>
}
