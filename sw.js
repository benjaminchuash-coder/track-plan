// Offline cache for the GitHub Pages copy of Track & Plan (and the Android test app that opens it).
// Network first, so a new version arrives the next time the app is opened online; the cached copy is used offline.
const C='tp-v1',CDN=['cdnjs.cloudflare.com','cdn.jsdelivr.net','fonts.googleapis.com','fonts.gstatic.com'];
self.addEventListener('install',e=>{self.skipWaiting();e.waitUntil(caches.open(C).then(c=>c.add('./').catch(()=>{})))});
self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));
self.addEventListener('fetch',e=>{const r=e.request,u=new URL(r.url);
 if(r.method!=='GET'||(u.origin!==location.origin&&!CDN.includes(u.hostname)))return;
 e.respondWith(fetch(r).then(res=>{if(res.ok||res.type==='opaque'){const k=res.clone();caches.open(C).then(c=>c.put(r,k))}return res})
  .catch(()=>caches.match(r,{ignoreSearch:true}).then(m=>m||(r.mode==='navigate'?caches.match('./'):Response.error()))))});
