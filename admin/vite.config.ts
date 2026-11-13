import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

// Dev or not is decided here from the command (`serve` is dev), never from NODE_ENV or an .env file.
export default defineConfig(({ command }) => ({
  plugins: [react(), tailwindcss()],
  server: { host: "127.0.0.1" },
  define: { __ADMIN_DEV__: JSON.stringify(command === "serve") },
}));
