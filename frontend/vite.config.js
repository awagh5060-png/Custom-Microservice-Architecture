import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// The browser only talks to Vite, so the services need no CORS settings.
// The more specific prefix comes first.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api/analytics': { target: process.env.GATEKEEPER_ANALYTICS_URL || 'http://localhost:8081' },
      '/api': { target: process.env.GATEKEEPER_MANAGEMENT_URL || 'http://localhost:8082' },
    },
  },
})
