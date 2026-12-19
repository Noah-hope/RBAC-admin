import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const target = env.RBAC_API_TARGET || 'http://127.0.0.1:8080'
  const reads = env.RBAC_WEBFLUX_TARGET || target
  return {
    plugins: [vue()],
    server: {
      port: 5173,
      strictPort: true,
      proxy: {
        '^/auth/(?:me|permissions/[^/?]+|api-permissions(?:/[^/?]+)?)(?:\\?|$)': { target: reads },
        '/auth': { target },
        '/api/v1': { target },
      },
    },
    build: {
      rollupOptions: {
        output: {
          manualChunks: { 'element-plus': ['element-plus'], vue: ['vue', 'vue-router', 'pinia'] },
        },
      },
    },
  }
})
