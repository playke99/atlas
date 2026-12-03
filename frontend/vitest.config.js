import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  test: {
    environment: 'jsdom',
    // Vitest 5.0.4 在 Vite 8（Rolldown）下默认 forks 池存在兼容问题
    // （worker 中 collectorContext.runner 为 undefined），改用 threads 池规避
    pool: 'threads',
    // 默认 5s 在重资源（jsdom + Element Plus mount + 后端实例并行）下偏紧，
    // 提到 15s 覆盖慢用例；hookTimeout 同步放宽避免 beforeEach 装配超时
    testTimeout: 15000,
    hookTimeout: 15000
  }
})
