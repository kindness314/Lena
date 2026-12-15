import { defineConfig } from "vite";
import { VitePWA } from "vite-plugin-pwa";

export default defineConfig({
  base: process.env.VITE_BASE ?? "/",
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          const chapter = /\/book-stories\/expansions\/([a-z0-9_]+)\/([1-6])[a-z]?\.ts$/.exec(id);
          if (chapter) return `story-${chapter[1]}-${chapter[2]}`;
        },
      },
    },
  },
  plugins: [
    VitePWA({
      registerType: "autoUpdate",
      injectRegister: "auto",
      includeAssets: ["icon-192.png", "icon-512.png", "art/story/CREDITS.md", "art/covers/CREDITS.md", "data/wordbooks-sources.md"],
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
        // 预缓存应用壳、全部轻量路由视图 chunk（含 campaign，确保首次断网进剧情不失败）与冷启动必需词库；大语料、分章正文与美术图走按需缓存
        globPatterns: [
          "index.html",
          "assets/*.{js,css}",
          "art/story/lena-avatar.webp",
          "data/{words,forms,sentences}.json",
          "data/wordbooks/index.json",
        ],
        globIgnores: [
          "assets/story-*-*-*.js",
          "assets/{zk,gk,cet4,cet6,ielts,toefl}-*.js",
          "assets/live2d-stage-*.js",
        ],
        maximumFileSizeToCacheInBytes: 8 * 1024 * 1024,
        navigateFallback: "index.html",
        navigateFallbackDenylist: [/\/data\//, /\/art\//],
        runtimeCaching: [
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/assets\/[^/]+\.(?:js|css)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-chunks-v2",
              expiration: { maxEntries: 120, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/data\/(?:lookup\.json|word-details\.json|articles-index\.json|articles\/[a-z0-9_]+\.json|chat-examples\/[a-z0-9_]+\.json|sentences\/[a-z0-9_]+\.json|wordbooks\/[a-z0-9_]+\.json|feed\.json|wordbooks-sources\.md)$/.test(url.pathname),
            handler: "StaleWhileRevalidate",
            options: {
              cacheName: "lena-corpus-v1",
              expiration: { maxEntries: 48, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/art\/story\/(?:.+)\.(?:webp|md)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-art-v2",
              expiration: { maxEntries: 260, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/art\/covers\/[^/]+\.(?:webp|md)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-covers-v1",
              expiration: { maxEntries: 140, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [0, 200] },
            },
          },
        ],
      },
    }),
  ],
});
