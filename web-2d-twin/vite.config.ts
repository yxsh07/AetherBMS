import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

const backendHttpTarget = process.env.VITE_BACKEND_PROXY_TARGET || "http://127.0.0.1:8080";
const backendWsTarget = backendHttpTarget.replace(/^http/i, "ws");

export default defineConfig({
  plugins: [react()],
  server: {
    host: "0.0.0.0",
    port: 5173,
    proxy: {
      "/api": {
        target: backendHttpTarget,
        changeOrigin: true,
      },
      "/health": {
        target: backendHttpTarget,
        changeOrigin: true,
      },
      "/ws": {
        target: backendWsTarget,
        ws: true,
        changeOrigin: true,
      },
    },
  },
});
