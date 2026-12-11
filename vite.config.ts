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
      includeAssets: ["icon-192.png", "icon-512.png", "art/story/CREDITS.md", "art/covers/CREDITS.md"],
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
        // 仅预缓存应用壳与冷启动必需词库；全量查词词典、小说、资讯、剧情分章、多词书例句包与大插画走按需缓存
        globPatterns: [
          "index.html",
          "assets/index-*.{js,css}",
          "art/story/lena-avatar.webp",
          "data/{words,forms,sentences,wordbooks}.json",
        ],
        maximumFileSizeToCacheInBytes: 8 * 1024 * 1024,
        navigateFallback: "index.html",
        runtimeCaching: [
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/assets\/[^/]+\.(?:js|css)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-chunks-v1",
              expiration: { maxEntries: 80, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/data\/(?:lookup\.json|word-details\.json|chat-examples\/[a-z0-9]+\.json|sentences\/[a-z0-9]+\.json|(?:articles|feed)\.json|wordbooks-sources\.md)$/.test(url.pathname),
            handler: "StaleWhileRevalidate",
            options: {
              cacheName: "lena-corpus-v1",
              expiration: { maxEntries: 30, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/art\/story\/(?:.+)\.(?:webp|md)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-art-v1",
              expiration: { maxEntries: 200, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/art\/covers\/[^/]+\.(?:webp|md)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-covers-v1",
              expiration: { maxEntries: 100, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
        ],
      },
    }),
  ],
});
