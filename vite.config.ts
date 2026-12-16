import { defineConfig } from "vite";
import { VitePWA } from "vite-plugin-pwa";

export default defineConfig({
  base: process.env.VITE_BASE ?? "/",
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
        // 预缓存应用壳、全部路由视图与 6 册剧情骨架 chunk（确保首次断网进剧情不缺骨架）与冷启动必需词库；大语料、分章 JSON 与 Live2D 引擎走按需缓存
        globPatterns: [
          "index.html",
          "live2d-sandbox.html",
          "assets/*.{js,css}",
          "art/story/lena-avatar.webp",
          "data/{words,forms,sentences}.json",
          "data/wordbooks/index.json",
        ],
        globIgnores: [
          "assets/live2d-stage-*.js",
        ],
        maximumFileSizeToCacheInBytes: 8 * 1024 * 1024,
        navigateFallback: "index.html",
        navigateFallbackDenylist: [/\/data\//, /\/art\//, /\/assets\//, /\/live2d-sandbox\.html(?:$|\?)/],
        runtimeCaching: [
          {
            urlPattern: ({ sameOrigin, url, request }) =>
              sameOrigin &&
              request.cache !== "reload" &&
              request.cache !== "no-store" &&
              /\/assets\/[^/]+\.(?:js|css)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-chunks-v2",
              expiration: { maxEntries: 120, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [200] },
              plugins: [
                {
                  cacheWillUpdate: async ({ request, response }) => {
                    if (!response || response.status !== 200 || response.type !== "basic" || response.redirected) return null;
                    const ct = (response.headers.get("content-type") || "").toLowerCase();
                    if (!ct) return null;
                    const path = new URL(request.url).pathname;
                    if (path.endsWith(".js")) return ct.includes("javascript") ? response : null;
                    if (path.endsWith(".css")) return ct.includes("css") ? response : null;
                    return null;
                  },
                },
              ],
            },
          },
          {
            urlPattern: ({ sameOrigin, url, request }) =>
              sameOrigin &&
              request.cache !== "reload" &&
              request.cache !== "no-store" &&
              /\/data\/(?:lookup\.json|word-details\.json|articles-index\.json|articles\/[a-z0-9_]+\.json|chat-examples\/[a-z0-9_]+\.json|sentences\/[a-z0-9_]+\.json|wordbooks\/[a-z0-9_]+\.json|stories\/[a-z0-9_]+\/[1-6]\.json|feed\.json|wordbooks-sources\.md)$/.test(url.pathname),
            handler: "StaleWhileRevalidate",
            options: {
              cacheName: "lena-corpus-v1",
              expiration: { maxEntries: 96, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [200] },
              plugins: [
                {
                  cacheWillUpdate: async ({ request, response }) => {
                    if (!response || response.status !== 200 || response.type !== "basic" || response.redirected) return null;
                    const ct = (response.headers.get("content-type") || "").toLowerCase();
                    if (!ct) return null;
                    const path = new URL(request.url).pathname;
                    if (path.endsWith(".json")) return ct.includes("json") || ct.includes("octet-stream") ? response : null;
                    if (path.endsWith(".md")) return ct.includes("markdown") || ct.includes("text/plain") ? response : null;
                    return null;
                  },
                },
              ],
            },
          },
          {
            urlPattern: ({ sameOrigin, url, request }) =>
              sameOrigin &&
              request.cache !== "reload" &&
              request.cache !== "no-store" &&
              /\/art\/story\/(?:.+)\.(?:json|md)$/.test(url.pathname),
            handler: "StaleWhileRevalidate",
            options: {
              cacheName: "lena-art-meta-v1",
              expiration: { maxEntries: 96, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [200] },
              plugins: [
                {
                  cacheWillUpdate: async ({ request, response }) => {
                    if (!response || response.status !== 200 || response.type !== "basic" || response.redirected) return null;
                    const ct = (response.headers.get("content-type") || "").toLowerCase();
                    if (!ct) return null;
                    const path = new URL(request.url).pathname;
                    if (path.endsWith(".json")) return ct.includes("json") || ct.includes("octet-stream") ? response : null;
                    if (path.endsWith(".md")) return ct.includes("markdown") || ct.includes("text/plain") ? response : null;
                    return null;
                  },
                },
              ],
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/art\/story\/(?:.+)\.webp$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-art-v2",
              expiration: { maxEntries: 460, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [200] },
              plugins: [
                {
                  cacheWillUpdate: async ({ response }) => {
                    if (!response || response.status !== 200 || response.type !== "basic" || response.redirected) return null;
                    const ct = (response.headers.get("content-type") || "").toLowerCase();
                    return ct.includes("image/webp") || ct.includes("octet-stream") ? response : null;
                  },
                },
              ],
            },
          },
          {
            urlPattern: ({ sameOrigin, url }) =>
              sameOrigin && /\/art\/covers\/[^/]+\.(?:webp|md)$/.test(url.pathname),
            handler: "CacheFirst",
            options: {
              cacheName: "lena-covers-v1",
              expiration: { maxEntries: 340, maxAgeSeconds: 60 * 60 * 24 * 30 },
              cacheableResponse: { statuses: [200] },
              plugins: [
                {
                  cacheWillUpdate: async ({ request, response }) => {
                    if (!response || response.status !== 200 || response.type !== "basic" || response.redirected) return null;
                    const ct = (response.headers.get("content-type") || "").toLowerCase();
                    if (!ct) return null;
                    const path = new URL(request.url).pathname;
                    if (path.endsWith(".webp")) return ct.includes("image/webp") || ct.includes("octet-stream") ? response : null;
                    if (path.endsWith(".md")) return ct.includes("markdown") || ct.includes("text/plain") ? response : null;
                    return null;
                  },
                },
              ],
            },
          },
        ],
      },
    }),
  ],
});
