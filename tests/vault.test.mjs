import {test} from 'node:test';
import assert from 'node:assert/strict';
import 'fake-indexeddb/auto';
import {webcrypto} from 'node:crypto';
import {Vault,videoId,deriveKey,seal,unseal} from '../app/vault.js';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
test('Accept video links and reject deceptive hosts and playlist links',()=>{
 for(const p of ['https://youtu.be/','https://www.youtube.com/watch?v=','https://music.youtube.com/watch?v=','https://youtube.com/shorts/'])assert.equal(videoId(p+'M7lc1UVf-VE'),'M7lc1UVf-VE');
 for(const p of ['https://youtube.com.evil.example/watch?v=M7lc1UVf-VE','https://youtube.com/playlist?list=123','javascript:alert(1)','garbage'])assert.equal(videoId(p),null);
});
test('Encryption rejects wrong passwords and modified ciphertext',async()=>{
 const salt=crypto.getRandomValues(new Uint8Array(16));const key=await deriveKey('a strong password',salt);
 const data=new TextEncoder().encode('private music');const box=await seal(key,data);
 assert.equal(new TextDecoder().decode(await unseal(key,box)),'private music');
 await assert.rejects(unseal(await deriveKey('incorrect password',salt),box));
 new Uint8Array(box.data)[0]^=1;await assert.rejects(unseal(key,box));
});
test('Vault stores encrypted audio and restores account, links and favourites',async()=>{
 const vault=new Vault();await vault.open();await vault.create('listener','a long test password');
 const saved=await vault.addLink('A favourite','हिंदी','https://youtu.be/M7lc1UVf-VE');
 await vault.edit({...saved,liked:true});
 const file=new File(['audio bytes'],'Private song.mp3',{type:'audio/mpeg'});
 const song=await vault.import(file);assert.equal(await(await vault.blob(song)).text(),'audio bytes');
 const stored=await vault.read('state');assert(stored.data instanceof ArrayBuffer);assert(!JSON.stringify(stored).includes('favourite'));
 vault.lock();await assert.rejects(vault.unlock('listener','wrong password'));
 await vault.unlock('listener','a long test password');assert.equal(vault.items.length,2);assert.equal(vault.items[1].liked,true);
 await vault.remove(song.id);assert.equal(await vault.read(song.id),undefined);assert.equal(vault.items.length,1);
});
