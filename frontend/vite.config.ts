import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Во время разработки запросы /api/... и фото /uploads/... Vite пересылает в Spring Boot на 8080
    proxy: {
      '/api': 'http://localhost:8080',
      '/uploads': 'http://localhost:8080', // фото туров
      // Вход через Google: адреса Spring Security.
      // changeOrigin: false — Spring видит адрес localhost:5173 и просит Google вернуть человека сюда же,
      // а не на 8080. Иначе после входа терялось, куда вернуться (например, к оформлению брони).
      '/oauth2': { target: 'http://localhost:8080', changeOrigin: false },
      '/login/oauth2': { target: 'http://localhost:8080', changeOrigin: false }
    }
  },
  build: {
    // Готовый сайт кладём прямо в Spring Boot — тогда всё работает с одного адреса localhost:8080
    outDir: '../src/main/resources/static',
    emptyOutDir: true
  }
});
