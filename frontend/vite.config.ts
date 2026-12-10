import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Spring Boot runs on https://localhost:8443. In development the Vite server (http://localhost:5173)
// forwards API calls and the sign-in pages to it, so the browser sees one origin and the session
// cookie and CSRF cookie work as in production.
const backend = process.env.MYXPENDS_BACKEND ?? 'https://localhost:8443'
const toBackend = { target: backend, changeOrigin: false, secure: false }

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': `${import.meta.dirname}/src` },
  },
  server: {
    proxy: {
      '/api': toBackend,
      '/login': toBackend,
      '/logout': toBackend,
      '/setup': toBackend,
      '/bank/callback': toBackend,
    },
  },
  build: {
    // Built straight into Spring Boot's static resources (see pom.xml, Phase C).
    outDir: '../target/classes/static',
    emptyOutDir: true,
    // One ~250 kB (gzipped) bundle, served from this computer: splitting it would not be noticeable.
    chunkSizeWarningLimit: 1000,
  },
})
