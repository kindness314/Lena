import { defineConfig } from "vite";
import { VitePWA } from "vite-plugin-pwa";

export default defineConfig({
  base: process.env.VITE_BASE ?? "/",
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          const chapter = /\/book-stories\/expansions\/([a-z0-9]+)\/([1-6])[a-z]?\.ts$/.exec(id);
          if (chapter) return `story-${chapter[1]}-${chapter[2]}`;
        },
      },
    },
  },
  plugins: [
    VitePWA({
      registerType: "autoUpdate",
      injectRegister: "auto",
      includeAssets: ["icon-192.png", "icon-512.png", "art/story/CREDITS.md"],
      manifest: {
        name: "Lena",
        short_name: "Lena",
        description: "和 Lena 聊天、读故事、刷英文原文。",
        start_url: "./",
        scope: "./",
        display: "standalone",
        background_color: "#f6f1ea",
        theme_color: "#f6f1ea",
        lang: "zh-CN",
        icons: [
          { src: "icon-192.png", sizes: "192x192", type: "image/png" },
          { src: "icon-512.png", sizes: "512x512", type: "image/png" },
          { src: "icon-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
        ],
      },
      workbox: {
        globPatterns: ["**/*.{js,css,html,png,webp,json}"],
        globIgnores: ["art/lena-*.png"],
        maximumFileSizeToCacheInBytes: 16 * 1024 * 1024,
        navigateFallback: "index.html",
      },
    }),
  ],
});
