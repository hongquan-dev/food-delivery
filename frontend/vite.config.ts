import path from 'node:path'
import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const backend = env.VITE_PROXY_TARGET || 'http://localhost:8080'

  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: { '@': path.resolve(import.meta.dirname, './src') },
    },
    build: {
      rolldownOptions: {
        output: {
          // Tách thư viện ra chunk riêng: trình duyệt cache lâu, đổi code app không phải tải lại vendor
          codeSplitting: {
            groups: [
              { name: 'react', test: /node_modules[\\/](react|react-dom|react-router|scheduler)[\\/]/ },
              { name: 'query', test: /node_modules[\\/](@tanstack[\\/]react-query|axios|zustand)[\\/]/ },
              {
                name: 'ui',
                test: /node_modules[\\/](motion|framer-motion|motion-dom|sonner|@radix-ui)[\\/]/,
              },
            ],
          },
        },
      },
    },
    server: {
      port: 5173,
      // Mọi request /api/** được chuyển tới VITE_PROXY_TARGET (fd-gateway-service), bỏ tiền tố /api.
      // Trình duyệt chỉ thấy origin của Vite nên cookie HttpOnly của fd-auth-service hoạt động, không vướng CORS.
      // Trong Docker, nginx.conf làm đúng việc này: sửa proxy ở đây thì sửa cả ở đó
      proxy: {
        '/api': {
          target: backend,
          changeOrigin: true,
          rewrite: (p) => p.replace(/^\/api/, ''),
          // Chuyển cả WebSocket (/api/notification/ws), cùng cách bỏ /api; Origin giữ nguyên là localhost:5173 để
          // notification-service kiểm tra theo notification.ws.allowed-origins
          ws: true,
          // Backend đặt cookie refresh_token với Path=/auth, nhưng trình duyệt gọi /api/auth/...: không đổi path
          // thì cookie không bao giờ được gửi kèm POST /api/auth/refresh và mọi lần làm mới phiên đều lỗi 401
          cookiePathRewrite: { '/auth': '/api/auth' },
        },
      },
    },
  }
})
