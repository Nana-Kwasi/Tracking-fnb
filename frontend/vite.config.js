import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  base: '/project-tracker/',
  plugins: [react()],
  server: {
    port: 3000
  }
})
