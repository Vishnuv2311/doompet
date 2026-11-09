const concepts = [
 {id:'window',name:'Pet Window',badge:'RECOMMENDED',short:'A little face. A big reason to stop.',description:'Cat takes the spotlight. A quiet health bar tells you how the day is going, without turning your home screen into a dashboard.',tags:'Pet first · Gentle presence · Tap to open Home'},
 {id:'dial',name:'Health Dial',badge:'MOST GLANCEABLE',short:'Know what’s left in a second.',description:'A bold health ring gives you the answer at a glance. Cat’s condition adds meaning to the number. Clear even on a busy wallpaper.',tags:'Health first · High contrast · Tap to open Home'},
 {id:'note',name:'Daily Note',badge:'MOST PERSONAL',short:'A small note from your Cat.',description:'An expressive line changes as your day unfolds. Warm paper, a tiny portrait, and just enough information to make you think twice.',tags:'Message first · Quiet character · Tap to open Home'}
];
const state={count:18,watching:true,theme:'dark',size:'wide',choice:null,active:null};
try{state.choice=localStorage.getItem('doompet-widget-choice')}catch{}
const $=s=>document.querySelector(s);
const icons=['<path d="M6 3h5l2 5-3 2c2 4 4 6 8 7l2-3 5 2v5c-12 2-21-7-19-18Z" transform="scale(.8)"/>','<rect x="3" y="4" width="18" height="14" rx="5"/><path d="m6 18-1 3 5-3M7 9h10M7 13h7"/>','<circle cx="12" cy="12" r="9"/><ellipse cx="12" cy="12" rx="4" ry="9"/><path d="M3 12h18"/>','<rect x="3" y="6" width="18" height="15" rx="4"/><circle cx="12" cy="13" r="4"/><path d="M8 6V3h8v3"/>'];
function widgetMarkup(id){
 const pet='<img class="pet" src="assets/cat_worried.png" alt="">';
 if(id==='window')return '<span class="wordmark">DOOMPET</span><span class="mini-arrow" aria-hidden="true">↗</span><div class="pool"></div>'+pet+'<div class="widget-copy"><p class="line"></p><p class="health"></p><div class="bar"><i></i></div></div>';
 if(id==='dial')return '<span class="wordmark">CAT’S HEALTH</span>'+pet+'<div class="ring"><svg viewBox="0 0 110 110" aria-hidden="true"><circle cx="55" cy="55" r="47"/><circle class="fill" cx="55" cy="55" r="47" pathLength="100" stroke-dasharray="100" stroke-dashoffset="36"/></svg><div class="ring-number"><span>32</span><small>of 50 left</small></div></div><div class="widget-copy"><p class="line"></p><p class="detail">Every reel counts.</p></div>';
 return '<span class="wordmark">A NOTE FROM CAT <span aria-hidden="true">↗</span></span><p class="line"></p><div class="note-rule"></div>'+pet+'<span class="note-footer"></span>';
}
$('#concepts').innerHTML=concepts.map((c,i)=>`<article class="concept" data-concept="${c.id}"><div class="concept-head"><h2><span class="number">0${i+1}</span>${c.name}</h2><span class="badge">${c.badge}</span></div><div class="phone-wrap"><div class="phone"><div class="statusbar"><span>9:41</span><i class="camera"></i><span class="status-icons" aria-hidden="true">▴ ▰</span></div><div class="launcher-date">Saturday, November 7</div><div class="launcher-clock">09:41</div><div class="widget-zone"><button class="widget ${c.id}" data-open="${c.id}">${widgetMarkup(c.id)}</button></div><div class="app-icons" aria-hidden="true">${icons.map(x=>`<span class="fake-app"><svg viewBox="0 0 24 24">${x}</svg></span>`).join('')}</div><div class="home-bar"></div></div></div><p class="tap-hint">Tap the widget to try the app transition ↗</p><div class="concept-copy"><p class="short">${c.short}</p><p>${c.description}</p><div class="tags">${c.tags}</div><button class="choose" data-choose="${c.id}" aria-pressed="false">Choose ${c.name}</button></div></article>`).join('');
function day(){const stage=Math.min(5,Math.floor(state.count/10));return {left:50-state.count,stage,art:['healthy','worried','worried','hurt','flinch','dead'][stage],line:state.watching?['All good.','Bit tense.','This is fine.','This is fine.','I can see the light.',"Cat didn’t make it."][stage]:'Not watching.'};}
function render(){
 const d=day(); $('#usage').value=state.count;$('#count-label').textContent=`${state.count} / 50`;$('#tracking').setAttribute('aria-pressed',!state.watching);
 document.querySelectorAll('[data-theme]').forEach(b=>b.setAttribute('aria-pressed',b.dataset.theme===state.theme));
 document.querySelectorAll('[data-size]').forEach(b=>b.setAttribute('aria-pressed',b.dataset.size===state.size));
 document.querySelectorAll('.concept').forEach(a=>{
  a.classList.toggle('light',state.theme==='light');const w=a.querySelector('.widget');w.classList.toggle('small',state.size==='small');w.classList.toggle('off',!state.watching);
  w.querySelector('.line').textContent=d.line;w.querySelector('.pet').src=`assets/cat_${d.art}.png`;
  const health=!state.watching?'Tap to reconnect':d.left?`Health ${d.left} of 50`:'Back at midnight';
  w.setAttribute('aria-label',`${concepts.find(c=>c.id===a.dataset.concept).name}. ${d.line} ${health}. Open DoomPet preview.`);
  if(w.querySelector('.health'))w.querySelector('.health').textContent=health;
  if(w.querySelector('.bar i'))w.querySelector('.bar i').style.width=`${d.left*2}%`;
  if(w.querySelector('.ring')){w.querySelector('.ring-number span').textContent=state.watching?d.left:'—';w.querySelector('.ring-number small').textContent=state.watching?'of 50 left':'tracking off';w.querySelector('.fill').style.strokeDashoffset=100-d.left*2;w.querySelector('.detail').textContent=!state.watching?'Tap to reconnect':d.left?'Every reel counts.':'Back at midnight.';}
  if(w.querySelector('.note-footer'))w.querySelector('.note-footer').textContent=health;
 });
 document.querySelectorAll('[data-choose]').forEach(b=>{const chosen=b.dataset.choose===state.choice;b.setAttribute('aria-pressed',chosen);b.textContent=(chosen?'Selected · ':'Choose ')+concepts.find(c=>c.id===b.dataset.choose).name});
 if(state.choice&&concepts.some(c=>c.id===state.choice))$('#selection').textContent=`Your pick: ${concepts.find(c=>c.id===state.choice).name}. Saved in this browser for your next visit.`;
 renderApp();
}
function renderApp(){const d=day();$('.app-shell').classList.toggle('light',state.theme==='light');$('#app-context').textContent=state.active?`OPENED FROM ${concepts.find(c=>c.id===state.active).name.toUpperCase()}`:'TODAY';$('#app-line').textContent=d.line;$('#app-cat').src=`assets/cat_${d.art}.png`;$('#app-cat').alt=state.watching?`Cat, ${d.art}`:'Cat, tracking paused';$('#app-cat').style.filter=state.watching?'':'grayscale(1)';$('#app-health-label').textContent=state.watching?'Cat’s health':'Tracking is off';$('#app-health-count').textContent=state.watching?`${d.left} / 50`:'—';$('.app-bar i').style.width=state.watching?`${d.left*2}%`:'0%';$('#app-description').textContent=!state.watching?'Reconnect tracking to see how Cat is really doing.':d.left?`${state.count} reels today. Every reel takes a little health. Give Cat a break.`:'Back at midnight. A new day, a fresh start.';$('#simulate').textContent=!state.watching?'Reconnect tracking · demo':d.left?'Scroll one reel · demo':'Daily limit reached';$('#simulate').disabled=state.watching&&!d.left;}
$('#usage').addEventListener('input',e=>{state.count=Number(e.target.value);render()});
$('#next-day').onclick=()=>{state.count=0;render()};$('#last-reel').onclick=()=>{state.count=50;render()};$('#tracking').onclick=()=>{state.watching=!state.watching;render()};
document.querySelectorAll('[data-theme]').forEach(b=>b.onclick=()=>{state.theme=b.dataset.theme;render()});document.querySelectorAll('[data-size]').forEach(b=>b.onclick=()=>{state.size=b.dataset.size;render()});
document.querySelectorAll('[data-open]').forEach(b=>b.onclick=()=>{state.active=b.dataset.open;renderApp();$('#app-dialog').showModal()});
document.querySelectorAll('[data-choose]').forEach(b=>b.onclick=()=>{state.choice=b.dataset.choose;try{localStorage.setItem('doompet-widget-choice',state.choice)}catch{}render()});
$('#close-app').onclick=()=>$('#app-dialog').close();$('#app-dialog').addEventListener('click',e=>{if(e.target===$('#app-dialog')){const r=e.target.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)e.target.close()}});
$('#simulate').onclick=()=>{if(!state.watching){state.watching=true;render();return}state.count=Math.min(50,state.count+1);render();const img=$('#app-cat');img.classList.remove('hit');void img.offsetWidth;img.classList.add('hit')};
$('#app-reset').onclick=()=>{state.count=0;render()};render();
