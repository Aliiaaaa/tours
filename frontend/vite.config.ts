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
      // Вход через Google: адреса Spring Security
      '/oauth2': 'http://localhost:8080',
      '/login/oauth2': 'http://localhost:8080'
    }
  },
  build: {
    // Готовый сайт кладём прямо в Spring Boot — тогда всё работает с одного адреса localhost:8080
    outDir: '../src/main/resources/static',
    emptyOutDir: true
  }
});
