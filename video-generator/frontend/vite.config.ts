import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  base: '/video/',
  plugins: [react()],
  server: {
    port: 5180,
    proxy: {
      // 前端 api.ts baseURL=/video-api；生产由 Nginx 反代 /video-api/ → 127.0.0.1:8430/api/
      '/video-api': {
        target: 'http://127.0.0.1:8430',
        changeOrigin: true,
        rewrite: (p) => p.replace(/^\/video-api/, '/api'),
      },
      // 兼容直连后端的调用
      '/api': 'http://127.0.0.1:8430',
    },
  },
})
