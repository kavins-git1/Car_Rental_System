import { createSlice, type PayloadAction } from '@reduxjs/toolkit'
import type { Session } from '../../types'

interface AuthState { session: Session | null; ready: boolean }
const initialState: AuthState = { session: null, ready: false }
const auth = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setSession(state, action: PayloadAction<Session | null>) {
      state.session = action.payload
      state.ready = true
    },
  },
})
export const { setSession } = auth.actions
export default auth.reducer
