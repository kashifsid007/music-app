import {Vault} from './vault.js';
const $=id=>document.getElementById(id);
const vault=new Vault();
let create=false,view='home',filter='all',editing=null,current=null,url=null,queue=[],ticket=0,installPrompt=null,busy=false,toastTimer;
const audio=$('audio');
function el(tag,text,cls){const n=document.createElement(tag);if(text)n.textContent=text;if(cls)n.className=cls;return n;}
function button(text,label,action,cls){const n=el('button',text,cls);n.setAttribute('aria-label',label);n.onclick=()=>run(action);return n;}
function toast(text){$('toast').textContent=text;$('toast').hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('toast').hidden=true,4500);}
async function run(action){try{await action();}catch(e){toast(e.name==='QuotaExceededError'?'Your browser storage is full. Remove a recording and try again.':e.message||'Something went wrong. Try again.');}}
window.addEventListener('unhandledrejection',e=>{e.preventDefault();toast(e.reason?.message||'Please try again.');});
async function init(){
 try{
  const account=await vault.open();create=!account;
  $('greeting').textContent=create?'Welcome to your rhythm.':'Your music awaits.';
  $('authHint').textContent=create?'Create your personal library on this device.':'Unlock the library saved on this device.';
  $('confirmation').hidden=!create;$('confirm').required=create;
  $('password').autocomplete=create?'new-password':'current-password';
  $('authSubmit').textContent=create?'Create my library':'Unlock library';
  $('boot').hidden=true;$('gate').hidden=false;
 }catch(e){$('boot').textContent='Storage is unavailable. Allow browser storage for this site, then reload.';}
}
$('auth').onsubmit=async e=>{
 e.preventDefault();if(busy)return;
 const name=$('username').value.trim(),pass=$('password').value;
 if(!name){$('authError').textContent='Enter a username.';return;}
 if(create&&pass!==$('confirm').value){$('authError').textContent='The passwords do not match.';return;}
 busy=true;$('authSubmit').disabled=true;$('authError').textContent='';
 try{
  if(create)await vault.create(name,pass);else await vault.unlock(name,pass);
  $('auth').reset();$('gate').hidden=true;$('app').hidden=false;$('owner').textContent='Signed in as '+vault.name;
  create=false;render();show('home');
 }catch(err){$('authError').textContent=err.message;}
 finally{busy=false;$('authSubmit').disabled=false;}
};
function show(tab){view=tab;for(const v of ['home','discover','library','favourites'])$(v+'View').hidden=v!==tab;document.querySelectorAll('[data-tab]').forEach(b=>{b.classList.toggle('selected',b.dataset.tab===tab);b.setAttribute('aria-current',b.dataset.tab===tab?'page':'false');});window.scrollTo({top:0});}
document.querySelectorAll('[data-tab]').forEach(b=>b.onclick=()=>show(b.dataset.tab));
$('explore').onclick=()=>show('discover');$('seeAll').onclick=()=>show('library');
function search(q){window.open('https://www.youtube.com/results?search_query='+encodeURIComponent(q),'_blank','noopener,noreferrer');}
$('searchOnline').onsubmit=e=>{e.preventDefault();const q=$('onlineQuery').value.trim();if(q)search(q);};
for(const [title,sub,q] of [['South Asia','CLASSICS & NEW VOICES','Hindi Tamil Punjabi Urdu Bengali songs'],['West Africa','RHYTHM & ROOTS','West African highlife afrobeat music'],['East Asia','CITY POP & BEYOND','Japanese city pop Korean indie music'],['Latin America','SOUL & CELEBRATION','Brazilian samba Cuban son music']]){
 const b=button('', 'Explore '+title,()=>{show('discover');$('onlineQuery').value=q;},'culture');b.append(el('strong',title),el('small',sub));$('cultures').append(b);
}
for(const [title,sub,q] of [['Hindi classics','The songs that stay','Hindi film songs 1960s 1970s official'],['New releases','Find your next favourite','new music releases official'],['Ghazals','Poetry in a melody','Urdu ghazals official'],['Around the world','From folk to modern sounds','world music traditional folk official'],['Arabic music','Voices across generations','Arabic music classics official'],['Indie discoveries','A different kind of familiar','independent music artists official']]){
 const b=button('','Search '+title,()=>search(q));b.append(el('strong',title),el('span',sub));$('discovery').append(b);
}
function visible(){const q=$('query').value.toLowerCase().trim(),group=$('collection').value;return vault.items.filter(t=>(!q||(t.title+' '+t.collection).toLowerCase().includes(q))&&(!group||t.collection===group)&&(filter==='all'||t.type===filter));}
function empty(parent,favourites=false){const box=el('div',null,'empty');box.append(el('h3',favourites?'Keep your favourites close':'Make room for your music'),el('p',favourites?'Tap the heart beside any song to find it here.':'Import your audio or save a YouTube video to start your collection.'));box.append(button(favourites?'Browse library':'＋ Add your first song','Add music',()=>favourites?show('library'):edit(),'primary'));parent.append(box);}
function list(target,items,favourites=false){const root=$(target);root.replaceChildren();if(!items.length)return empty(root,favourites);for(const t of items){const row=el('div',null,'song '+t.type+(current?.id===t.id?' playing':''));const play=()=>{queue=items.filter(x=>x.type==='local').map(x=>x.id);return playTrack(t);};const art=button(t.type==='youtube'?'▶':'♪','Play '+t.title,play,'thumb');const main=button('', 'Play '+t.title,play,'song-main');main.append(el('strong',t.title),el('small',[t.type==='youtube'?'YouTube':'On device',t.collection].filter(Boolean).join(' · ')));row.append(art,main,button(t.liked?'♥':'♡',(t.liked?'Unfavourite ':'Favourite ')+t.title,async()=>{if(busy)return;busy=true;try{await vault.edit({...t,liked:!t.liked});render();}finally{busy=false;}},'heart'+(t.liked?' liked':'')),button('⋯','Edit '+t.title,()=>edit(t),'edit'));root.append(row);}}
function render(){const previous=$('collection').value;const groups=[...new Set(vault.items.map(t=>t.collection).filter(Boolean))].sort();$('collection').replaceChildren(new Option('All collections',''),...groups.map(g=>new Option(g,g)));$('collection').value=groups.includes(previous)?previous:'';$('groupOptions').replaceChildren(...groups.map(g=>new Option(g,g)));list('recent',vault.items.slice(0,5));list('songs',visible());list('favourites',vault.items.filter(t=>t.liked),true);if(current){current=vault.items.find(t=>t.id===current.id);if(current)describe();else stop();}}
$('query').oninput=()=>list('songs',visible());$('collection').onchange=()=>list('songs',visible());
for(const [id,value]of[['allFilter','all'],['localFilter','local'],['youtubeFilter','youtube']])$(id).onclick=()=>{filter=value;for(const b of ['allFilter','localFilter','youtubeFilter'])$(b).classList.toggle('active',b===id);list('songs',visible());};
function edit(t=null){editing=t;$('addForm').reset();$('editorTitle').textContent=t?'Edit song':'Add to your library';$('importArea').hidden=!!t;$('urlLabel').hidden=!!t;$('url').required=!t;$('title').value=t?.title||'';$('group').value=t?.collection||'';$('remove').hidden=!t;$('editError').textContent='';$('addDialog').showModal();}
$('addTop').onclick=()=>edit();
$('addForm').onsubmit=async e=>{e.preventDefault();if(busy)return;busy=true;$('save').disabled=true;try{const title=$('title').value.trim(),collection=$('group').value.trim();if(!title)throw Error('Enter a song title.');if(editing)await vault.edit({...editing,title,collection});else await vault.addLink(title,collection,$('url').value);render();$('addDialog').close();toast('Saved to your library.');}catch(err){$('editError').textContent=err.message;}finally{busy=false;$('save').disabled=false;}};
$('files').onchange=()=>run(async()=>{if(busy)return;busy=true;const files=[...$('files').files];let count=0;try{for(const file of files){toast('Importing '+file.name+'…');await vault.import(file);count++;}if(count){render();$('addDialog').close();toast(count+' song'+(count===1?'':'s')+' saved on this device.');}}finally{busy=false;$('files').value='';if(count)render();}});
$('remove').onclick=()=>run(async()=>{if(busy||!editing)return;if(!confirm('Remove “'+editing.title+'” from this device? Keep your original audio file if you want to import it again.'))return;busy=true;try{await vault.remove(editing.id);render();$('addDialog').close();}finally{busy=false;}});
document.querySelectorAll('.close').forEach(b=>b.onclick=()=>{if(!busy)b.closest('dialog').close();});
$('addDialog').addEventListener('cancel',e=>{if(busy)e.preventDefault();});
function stop(){ticket++;audio.pause();audio.removeAttribute('src');audio.load();if(url){URL.revokeObjectURL(url);url=null;}$('video').replaceChildren();$('mini').hidden=true;current=null;if($('playerDialog').open)$('playerDialog').close();if('mediaSession'in navigator)navigator.mediaSession.metadata=null;}
function describe(){if(!current)return;$('miniTitle').textContent=$('playingTitle').textContent=current.title;$('miniDetail').textContent=$('playingCollection').textContent=current.collection||'On your device';}
async function playTrack(t){
 stop();current=t;const token=ticket;describe();const video=t.type==='youtube';$('art').hidden=video;$('localControls').hidden=video;$('openYoutube').hidden=$('videoNote').hidden=!video;
 if(video){const frame=document.createElement('iframe');frame.src='https://www.youtube-nocookie.com/embed/'+t.id.slice(3);frame.title='YouTube video player';frame.allow='encrypted-media; fullscreen; picture-in-picture';frame.allowFullscreen=true;$('video').append(frame);$('openYoutube').href='https://www.youtube.com/watch?v='+t.id.slice(3);$('playerDialog').showModal();}
 else{try{const blob=await vault.blob(t);if(token!==ticket||!vault.key)return;url=URL.createObjectURL(blob);audio.src=url;$('mini').hidden=false;await audio.play();}catch(e){if(token!==ticket)return;toast('Could not play this file. Try MP3 or WAV, or press Play again.');}}
 render();if(current&&'mediaSession'in navigator&&typeof MediaMetadata!=='undefined'&&!video){navigator.mediaSession.metadata=new MediaMetadata({title:t.title,album:t.collection||'Raag'});}
}
function skip(delta,wrap=true){const songs=queue.map(id=>vault.items.find(t=>t.id===id)).filter(Boolean);const i=songs.findIndex(t=>t.id===current?.id)+delta;if(songs.length&&(wrap||i<songs.length))return playTrack(songs[(i+songs.length)%songs.length]);}
$('previous').onclick=()=>run(()=>skip(-1));$('next').onclick=$('miniNext').onclick=()=>run(()=>skip(1));audio.onended=()=>run(()=>skip(1,false));
$('miniPlay').onclick=()=>run(()=>audio.paused?audio.play():audio.pause());audio.onplay=()=>{$('miniPlay').textContent='Ⅱ';$('miniPlay').setAttribute('aria-label','Pause');};audio.onpause=()=>{$('miniPlay').textContent='▶';$('miniPlay').setAttribute('aria-label','Play');};
audio.onerror=()=>{if(current?.type==='local')toast('This browser could not play the file. Try MP3 or WAV.');};
$('expandPlayer').onclick=()=>$('playerDialog').showModal();$('closePlayer').onclick=()=>$('playerDialog').close();
$('playerDialog').addEventListener('close',()=>{if(current?.type==='youtube'){stop();render();}});
document.addEventListener('visibilitychange',()=>{if(document.hidden&&current?.type==='youtube'){stop();render();}});
if('mediaSession'in navigator){for(const [action,callback]of[['play',()=>audio.play()],['pause',()=>audio.pause()],['nexttrack',()=>skip(1)],['previoustrack',()=>skip(-1)]]){try{navigator.mediaSession.setActionHandler(action,()=>run(callback));}catch{}}}
$('settingsButton').onclick=()=>$('settingsDialog').showModal();$('lock').onclick=async()=>{if(busy){toast('Wait for the current import to finish.');return;}stop();$('settingsDialog').close();vault.lock();$('app').hidden=true;await init();};
window.addEventListener('beforeinstallprompt',e=>{e.preventDefault();installPrompt=e;});
$('install').onclick=()=>run(async()=>{if(installPrompt){await installPrompt.prompt();installPrompt=null;}else toast('Use your browser menu to add Raag to your Home screen. See the instructions below.');});
$('persistent').onclick=()=>run(async()=>{const kept=await navigator.storage?.persist?.();toast(kept?'Browser will help keep your library on this device.':'Your browser manages storage automatically. Keep your original music files.');});
function connection(){$('connection').textContent=navigator.onLine?'ON YOUR DEVICE':'OFFLINE MODE';}window.addEventListener('online',connection);window.addEventListener('offline',connection);connection();
if('serviceWorker'in navigator)navigator.serviceWorker.register('./sw.js').catch(()=>{});
init();
