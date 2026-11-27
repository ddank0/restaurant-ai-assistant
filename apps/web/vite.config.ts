import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  optimizeDeps: {
    include: ['@restaurant-ai/contracts'],
  },
  build: {
    commonjsOptions: {
      include: [/contracts/, /node_modules/],
    },
  },
  server: {
    port: Number(process.env.WEB_PORT ?? 5173),
    host: true,
  },
});
