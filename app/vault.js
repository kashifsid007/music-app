// Device-local encrypted storage. The password and derived key never enter IndexedDB.
const enc = new TextEncoder();
const dec = new TextDecoder();
export function videoId(input) {
  try {
    const u = new URL(input.trim());
    if (!['https:', 'http:'].includes(u.protocol)) return null;
    const h = u.hostname.replace(/^www\./, '');
    const [_, kind, value] = u.pathname.split('/');
    let id;
    if (h === 'youtu.be') id = kind;
    if (['youtube.com', 'm.youtube.com', 'music.youtube.com'].includes(h)) {
      if (kind === 'watch') id = u.searchParams.get('v');
      if (['shorts', 'live', 'embed'].includes(kind)) id = value;
    }
    return /^[\w-]{11}$/.test(id || '') ? id : null;
  } catch { return null; }
}
export async function deriveKey(password, salt) {
  const material = await crypto.subtle.importKey('raw', enc.encode(password), 'PBKDF2', false, ['deriveKey']);
  return crypto.subtle.deriveKey({name:'PBKDF2', salt, iterations:310000, hash:'SHA-256'}, material,
    {name:'AES-GCM', length:256}, false, ['encrypt','decrypt']);
}
export async function seal(key, bytes) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const data = await crypto.subtle.encrypt({name:'AES-GCM', iv}, key, bytes);
  return {iv, data};
}
export function unseal(key, pack) {
  return crypto.subtle.decrypt({name:'AES-GCM', iv:pack.iv}, key, pack.data);
}
export class Vault {
  constructor() { this.key = null; this.items = []; this.name = ''; }
  async open() {
    this.db = await new Promise((resolve,reject) => {
      const req = indexedDB.open('raag-mobile-v1',1);
      req.onupgradeneeded = () => req.result.createObjectStore('vault');
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
      req.onblocked = () => reject(Error('Close other Raag tabs and try again.'));
    });
    return this.read('account');
  }
  async read(id) {
    return new Promise((resolve,reject) => {
      const tx = this.db.transaction('vault','readonly');
      const req = tx.objectStore('vault').get(id);
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error);
    });
  }
  async write(entries, removals=[]) {
    return new Promise((resolve,reject) => {
      const tx = this.db.transaction('vault','readwrite');
      const store = tx.objectStore('vault');
      for (const [id,value] of entries) store.put(value,id);
      for (const id of removals) store.delete(id);
      tx.oncomplete = resolve;
      tx.onabort = tx.onerror = () => reject(tx.error || Error('Storage unavailable.'));
    });
  }
  async create(name,password) {
    if (await this.read('account')) throw Error('An account already exists on this device. Refresh to sign in.');
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const key = await deriveKey(password,salt);
    const state = await seal(key,enc.encode(JSON.stringify({name,items:[]})));
    await this.write([['account',{salt,version:1}],['state',state]]);
    this.key=key; this.name=name; this.items=[];
  }
  async unlock(name,password) {
    const account = await this.read('account');
    const key = await deriveKey(password,account.salt);
    let state;
    try { state=JSON.parse(dec.decode(await unseal(key,await this.read('state')))); }
    catch { throw Error('Check your username and password.'); }
    if (state.name !== name) throw Error('Check your username and password.');
    this.key=key; this.name=state.name; this.items=state.items;
  }
  lock() { this.key=null; this.items=[]; this.name=''; }
  async update(items, entries=[], removals=[]) {
    if (!this.key) throw Error('Unlock your library first.');
    const state = await seal(this.key, enc.encode(JSON.stringify({name:this.name,items})));
    await this.write([['state',state],...entries],removals);
    this.items=items;
  }
  async addLink(title,collection,url) {
    const id = videoId(url);
    if (!id) throw Error('Paste a YouTube video link. Playlist and search links are unsupported.');
    if (this.items.some(t => t.id === 'yt-'+id)) throw Error('This video is already in your library.');
    const item={id:'yt-'+id,type:'youtube',title,collection,liked:false,added:Date.now()};
    await this.update([item,...this.items]);
    return item;
  }
  async import(file) {
    if (file.size > 60*1024*1024) throw Error('Choose an audio file smaller than 60 MB.');
    if (!/\.(mp3|m4a|aac|flac|wav|ogg|opus|webm)$/i.test(file.name)) throw Error('Choose an MP3, M4A, AAC, FLAC, WAV, OGG, Opus or WebM audio file.');
    const id=crypto.randomUUID();
    const item={id,type:'local',title:file.name.replace(/\.[^.]+$/,''),collection:'On my device',
      mime:file.type||'audio/mpeg',liked:false,added:Date.now()};
    const audio=await seal(this.key,await file.arrayBuffer());
    await this.update([item,...this.items],[[id,audio]]);
    return item;
  }
  async blob(item) {
    if (!this.key) throw Error('Unlock your library first.');
    const stored=await this.read(item.id);
    if (!stored) throw Error('This recording is missing. Import it again.');
    return new Blob([await unseal(this.key,stored)],{type:item.mime});
  }
  async edit(item) { await this.update(this.items.map(t=>t.id===item.id?item:t)); }
  async remove(id) { await this.update(this.items.filter(t=>t.id!==id),[],[id]); }
}
