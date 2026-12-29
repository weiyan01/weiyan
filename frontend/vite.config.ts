import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

// Development requests use the same origin and are forwarded to the existing gateway.
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: { '/api': { target: process.env.GATEWAY_URL || 'http://localhost:8080' } },
  },
  test: { environment: 'jsdom', clearMocks: true },
})
