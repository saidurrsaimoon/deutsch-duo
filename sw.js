const CACHE_NAME = "our-life-offline-v61";
const APP_SHELL = [
  "./",
  "./index.html",
  "./app.bundle.js",
  "./chat.html",
  "./manifest.json",
  "./icon-192.png",
  "./icon-512.png",
  "./badge-72.png",
  "./saimoon.png",
  "./nadiya.png"
];

const isFirebaseRequest = url =>
  /(^|\\.)((googleapis|firebaseio|firebasestorage|firebaseapp|gstatic)\\.com)$/.test(url.hostname) ||
  url.hostname.includes("firebase") ||
  url.hostname.includes("our-life-push-api");

self.addEventListener("install", event => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE_NAME);
    // Cache every shell file independently: one missing optional asset must not
    // prevent the service worker from installing and keeping the app launchable.
    await Promise.allSettled(APP_SHELL.map(async path => {
      const request = new Request(path, { cache: "reload" });
      const response = await fetch(request);
      if (response.ok) await cache.put(request, response);
    }));
    await self.skipWaiting();
  })());
});

self.addEventListener("activate", event => {
  event.waitUntil((async () => {
    const keys = await caches.keys();
    await Promise.all(keys.filter(key => key.startsWith("our-life-") && key !== CACHE_NAME).map(key => caches.delete(key)));
    await self.clients.claim();
  })());
});

self.addEventListener("fetch", event => {
  const request = event.request;
  if (request.method !== "GET") return;

  const url = new URL(request.url);
  const sameOrigin = url.origin === self.location.origin;
  if (isFirebaseRequest(url)) return;

  // App navigation: always try the newest page first, but never strand the
  // user on a blank page when the network is unavailable.
  if (sameOrigin && request.mode === "navigate") {
    event.respondWith((async () => {
      const cache = await caches.open(CACHE_NAME);
      try {
        const fresh = await fetch(request);
        if (fresh && fresh.ok) {
          await cache.put("./index.html", fresh.clone());
          return fresh;
        }
      } catch (_) {}
      return (await cache.match("./index.html")) ||
        (await cache.match("./")) ||
        new Response("Our Life is not cached yet. Connect once, open the app, then try offline again.", {
          status: 503, headers: { "Content-Type": "text/plain; charset=utf-8" }
        });
    })());
    return;
  }

  const cacheableAsset = sameOrigin ||
    request.destination === "image" ||
    request.destination === "font" ||
    request.destination === "style";

  if (!cacheableAsset) return;

  event.respondWith((async () => {
    const cache = await caches.open(CACHE_NAME);
    const cached = await cache.match(request);
    if (cached) {
      // Serve saved assets immediately; refresh them in the background while online.
      event.waitUntil(fetch(request).then(response => {
        if (response && (response.ok || response.type === "opaque")) return cache.put(request, response);
      }).catch(() => {}));
      return cached;
    }
    try {
      const response = await fetch(request);
      if (response && (response.ok || response.type === "opaque")) {
        await cache.put(request, response.clone());
      }
      return response;
    } catch (_) {
      return new Response("", { status: 504, statusText: "Offline asset not cached" });
    }
  })());
});

self.addEventListener("notificationclick", event => {
  event.notification.close();
  const target = event.notification.data && event.notification.data.url
    ? new URL(event.notification.data.url, self.location.href).href
    : new URL("./", self.location.href).href;
  event.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then(async list => {
    const sameApp = list.find(client => new URL(client.url).origin === self.location.origin);
    if (sameApp) {
      try { await sameApp.navigate(target); } catch (_) {}
      return sameApp.focus();
    }
    return self.clients.openWindow(target);
  }));
});

self.addEventListener("push", event => {
  let data = {};
  try { data = event.data.json(); } catch (_) {}
  const payload = data.data || data;
  const note = data.notification || {};
  const title = payload.title || note.title || "Our Life";
  const icon = /^(saimoon|nadiya)$/i.test(title) ? title.toLowerCase() + ".png" : "icon-192.png";
  event.waitUntil(self.registration.showNotification(title, {
    body: payload.body || note.body || "New message",
    icon,
    badge: "badge-72.png",
    tag: "chat",
    renotify: true,
    vibrate: [80, 40, 80],
    timestamp: Date.now()
  }));
});
