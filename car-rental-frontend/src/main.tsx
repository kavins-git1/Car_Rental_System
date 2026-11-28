import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { Provider } from 'react-redux'
import { BrowserRouter } from 'react-router-dom'
import '@fontsource/outfit/latin-400.css'
import '@fontsource/outfit/latin-500.css'
import '@fontsource/outfit/latin-600.css'
import '@fontsource/outfit/latin-700.css'
import App from './App'
import { store } from './redux/store'
import './styles.css'

createRoot(document.getElementById('root')!).render(<StrictMode>
  <Provider store={store}><BrowserRouter><App /></BrowserRouter></Provider>
</StrictMode>)
