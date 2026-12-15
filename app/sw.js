const CACHE='raag-shell-v1';
const ROOT=new URL('./',self.location.href);
const assets=['./','index.html','style.css','main.js','vault.js','manifest.webmanifest','icons/icon-192.png','icons/icon-512.png','icons/apple-touch-icon.png'].map(p=>new URL(p,ROOT).href);
self.addEventListener('install',e=>e.waitUntil(caches.open(CACHE).then(c=>c.addAll(assets))));
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith('raag-shell-')&&k!==CACHE).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',e=>{
 if(e.request.method!=='GET'||new URL(e.request.url).origin!==ROOT.origin)return;
 if(!assets.includes(e.request.url)&&e.request.mode!=='navigate')return;
 e.respondWith(fetch(e.request).then(response=>{if(response.ok&&assets.includes(e.request.url)){const copy=response.clone();e.waitUntil(caches.open(CACHE).then(c=>c.put(e.request,copy)));}return response;}).catch(async()=>await caches.match(e.request)||(e.request.mode==='navigate'?await caches.match(new URL('index.html',ROOT).href):Response.error())));
});
