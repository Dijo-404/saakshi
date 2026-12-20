import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// The 3D chunk is lazy-loaded after first paint, so its size does not block the page.
export default defineConfig({ plugins: [react()], build: { chunkSizeWarningLimit: 1000 } })
