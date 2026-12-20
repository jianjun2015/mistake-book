import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import path from 'path'

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  build: {
    // antd 组件库单块约 1.1MB（gzip 后约 360KB），单独拆块并放宽告警阈值
    chunkSizeWarningLimit: 1200,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return undefined
          const p = id.replace(/\\/g, '/')
          if (/node_modules\/(react|react-dom|scheduler)\//.test(p)) return 'react'
          if (/node_modules\/(antd|@ant-design|@rc-component|rc-[^/]+)\//.test(p)) return 'antd'
          if (/node_modules\/(jspdf|html2canvas|canvg|dompurify|fflate|core-js)\//.test(p)) return 'pdf'
          return 'vendor'
        },
      },
    },
  },
  server: {
    host: '0.0.0.0',
    port: 3000,
    allowedHosts: ['ty66666.cloud', 'www.ty66666.cloud'],
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:9999',
        changeOrigin: true,
      },
      '/uploads': {
        target: 'http://127.0.0.1:9999',
        changeOrigin: true,
      },
    },
  },
})
