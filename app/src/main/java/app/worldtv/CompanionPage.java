package app.worldtv;

/**
 * The companion website: settings, your own channels, backup, restore and diagnostics, for a phone or computer on
 * the home network. The settings are drawn from SettingsModel, so they are always laid out like the app's.
 */
final class CompanionPage {
    private CompanionPage() {}

    static final String HTML = """
<!doctype html><html lang='en'><head><meta charset='utf-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'>
<title>WorldTV</title>
<link rel='icon' type='image/png' href='/worldtv/icon.png'><link rel='apple-touch-icon' href='/worldtv/icon.png'>
<style>
:root{color-scheme:dark}*{box-sizing:border-box}[hidden]{display:none!important}
body{font-family:system-ui,sans-serif;background:#0D1117;color:#E6EDF3;margin:0;line-height:1.5}
.app{display:grid;grid-template-columns:250px minmax(0,1fr);max-width:1080px;margin:0 auto}
aside{position:sticky;top:0;height:100vh;overflow:auto;padding:24px 12px}
.brand{display:flex;align-items:center;gap:10px;font-size:22px;font-weight:700;padding:0 12px 16px}.brand img{border-radius:7px}
nav{display:flex;flex-direction:column;gap:2px}
nav a{display:flex;gap:10px;padding:9px 12px;border-radius:10px;color:#C9D1D9;text-decoration:none;font-size:15px;font-weight:600;white-space:nowrap}nav a:hover{background:#161B22}nav a.on{background:#2563EB;color:#fff}
nav i{font-style:normal;width:22px;text-align:center}nav span{color:#8B949E;font-size:12px;font-weight:700;letter-spacing:.06em;text-transform:uppercase;padding:14px 12px 4px}
main{padding:24px 24px 80px}
h1{margin:0 0 4px;font-size:26px}h2{margin:0 0 4px;font-size:17px}h3{margin:20px 0 6px;font-size:15px}
.desc{margin-bottom:18px}.head{color:#8B949E;font-size:12px;font-weight:700;letter-spacing:.06em;text-transform:uppercase;margin:22px 4px 8px}
.card,.set{background:#161B22;border:1px solid #30363D;border-radius:12px}.card{padding:20px;margin-bottom:16px}
.set{display:flex;align-items:center;gap:16px;padding:12px 16px;margin-bottom:6px}.set>div{flex:1;min-width:0;overflow-wrap:anywhere}.set b{font-size:15px}.set p{margin:0;font-size:13px}.set button,.set select,.set input{margin:0;flex:none}
p{color:#9DA7B3;font-size:14px;margin:0 0 12px}
.notes{padding:14px 16px;margin-bottom:6px}.notes h2{font-size:15px;margin:0}.notes p{font-size:13px}.notes p:last-child{margin:0}
button{background:#2563EB;color:#fff;border:0;border-radius:8px;padding:11px 16px;font-size:15px;font-weight:600;cursor:pointer;margin:4px 8px 4px 0}
button.plain{background:#21262D;border:1px solid #30363D}button:disabled{opacity:.45;cursor:default}
:focus-visible{outline:2px solid #58A6FF;outline-offset:2px}
input[type=text],input[type=url],select{width:100%;background:#0D1117;color:#E6EDF3;border:1px solid #30363D;border-radius:8px;padding:10px 12px;font:inherit;font-size:16px}
.set select{width:auto;max-width:48%;font-size:15px}
input[role=switch]{appearance:none;width:46px;height:26px;border-radius:13px;background:#30363D;position:relative;cursor:pointer;transition:background .15s}
input[role=switch]::after{content:'';position:absolute;top:3px;left:3px;width:20px;height:20px;border-radius:50%;background:#fff;transition:left .15s}
input[role=switch]:checked{background:#2563EB}input[role=switch]:checked::after{left:23px}
input[type=file]{color:#E6EDF3;margin:0 0 10px;display:block;max-width:100%}
label{font-size:14px}.row{margin:10px 0}.field{display:block;margin:0 0 12px}.field input{margin-top:4px}
.seg{display:flex;gap:16px;margin:0 0 12px;border:0;padding:0}
pre{background:#0D1117;border:1px solid #30363D;border-radius:8px;padding:12px;margin:0;font-size:12px;white-space:pre-wrap;overflow-wrap:anywhere;max-height:360px;overflow:auto}
details{border-top:1px solid #30363D;padding:10px 0}summary{cursor:pointer;font-size:14px;overflow-wrap:anywhere}details pre{margin-top:8px}
.bad{color:#FF7B72}#sessions pre{margin:8px 0}#sessions details details{margin-left:12px}
[role=status]{font-size:14px;color:#58A6FF;min-height:21px;margin-top:8px}
#off{position:fixed;inset:0;z-index:9;background:#0D1117;display:none;align-items:center;justify-content:center;padding:24px;overflow:auto}body.off{overflow:hidden}body.off #off{display:flex}
.offc{max-width:440px;text-align:center}.offc h2{font-size:22px;margin:18px 0 6px}.offc ol{text-align:left;color:#C9D1D9;font-size:14px;padding-left:22px;margin:18px 0}.offc li{margin:8px 0}
.offc img{display:block;margin:0 auto 18px;border-radius:15px}.spin{width:40px;height:40px;margin:0 auto;border-radius:50%;border:4px solid #30363D;border-top-color:#2563EB;animation:sp 1s linear infinite}@keyframes sp{to{transform:rotate(360deg)}}@media(prefers-reduced-motion:reduce){.spin{animation-duration:4s}}
@media(max-width:760px){.app{display:block}aside{height:auto;z-index:5;background:#0D1117;border-bottom:1px solid #30363D;padding:12px 12px 8px}.brand{padding:0 4px 8px;font-size:19px}
nav{flex-direction:row;overflow-x:auto;scrollbar-width:none}nav::-webkit-scrollbar{display:none}nav a{flex:none;padding:7px 11px;font-size:14px;gap:6px}nav i{width:auto}nav span{display:none}main{padding:18px 14px 70px}}
.pair{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(275px,100%),1fr));gap:12px}
.metric{display:flex;justify-content:space-between;align-items:baseline;gap:12px;margin-top:9px;font-size:14px;overflow-wrap:anywhere}
.metric b{flex:none;font-variant-numeric:tabular-nums;color:#93C5FD}
.chart{display:flex;height:105px;margin:12px 0}
.chart button{flex:1;min-width:0;display:flex;align-items:end;margin:0;padding:4px 2px;background:transparent;border-radius:4px}
.chart button[aria-pressed=true]{background:#29415F;box-shadow:inset 0 0 0 1px #93C5FD}
.chart span{width:100%;min-height:3px;background:#526477;border-radius:4px 4px 0 0}
.reading{display:flex;gap:4px 12px;flex-wrap:wrap;font-size:14px;font-variant-numeric:tabular-nums}
.reading span:first-of-type{color:#93C5FD}.reading span:last-of-type{color:#6EE7B7}
#peers .set{flex-wrap:wrap;padding:12px 0;border-width:1px 0 0;border-radius:0;gap:8px}
#peers .set>div{flex-basis:180px}#peers button{margin:0}
#libraryRows summary,#libraryRows b{overflow-wrap:anywhere}
</style></head><body>
<div class='app'><aside><div class='brand'><img src='/worldtv/icon.png' alt='' width='32' height='32'>WorldTV</div>
<nav id='nav'><a href='#channels'><i>➕</i>Add channels</a><a href='#library'><i>📁</i>Groups &amp; Recent</a><a href='#backup'><i>💾</i>Backup &amp; sync</a><a href='#diagnostics'><i>🩺</i>Diagnostics</a><a href='#stats'><i>📊</i>Stats</a><span>Settings</span></nav></aside><main>

<section id='t_channels' hidden><h1>Add channels</h1><p class='desc'>Add your own TV channels and radio stations. They appear in My channels and My stations on the TV.</p>
<div class='card'><fieldset class='seg' aria-label='What to add'><label><input type='radio' name='kind' value='tv' checked> TV channel</label><label><input type='radio' name='kind' value='radio'> Radio station</label></fieldset>
<label class='field'>Link<input id='link' type='url' placeholder='https://…' autocomplete='off' autocapitalize='none' spellcheck='false'></label>
<p>A stream link, or a link to an .m3u or .pls playlist to add many at once.</p>
<label class='field'>Name (optional)<input id='name' type='text' maxlength='120' autocomplete='off'></label>
<button id='add'>Add</button>
<h3>Or from a playlist file</h3>
<input id='list' type='file' accept='.m3u,.pls,.txt,audio/x-mpegurl,audio/x-scpls' aria-label='Playlist file'>
<button id='addFile' class='plain'>Add everything in the file</button>
<div id='addMsg' role='status'></div></div>
<div id='mine'></div></section>

<section id='t_stats' hidden><button class='plain' style='float:right' id='refreshStats'>Refresh</button>
<h1>Stats</h1><p>Viewing and listening on this TV</p><div id='statsMsg' role='status'></div><div id='statsRows'></div></section>
<section id='t_library' hidden><button class='plain' style='float:right' id='refreshLibrary'>Refresh</button>
<h1>Groups &amp; Recent</h1><p>Saved channels and stations on this TV</p><div id='libraryMsg' role='status'></div><div id='libraryRows'></div></section>
<section id='t_settings' hidden><h1 id='setTitle'></h1><div id='setRows'></div><div id='setMsg' role='status'></div></section>

<section id='t_backup' hidden><h1>Backup &amp; sync</h1>
<div class='card' id='syncBox'><h2>Sync with another TV</h2>
<p>Open WorldTV on the other TV on your home network. Choose which setup to keep, then select Allow on the other TV.</p>
<button id='findTvs'>Find TVs</button><button class='plain' id='cancelSync' hidden>Cancel</button>
<div id='syncMsg' role='status'></div><div id='peers'></div></div>
<h2>Backup</h2><p class='desc'>Settings, groups, your own channels and stations, Recent and stats.</p>
<div class='card'><h2>Save</h2><p>Keep the file somewhere safe. It includes your own channels' links and what was watched.</p>
<button id='save'>Download backup</button></div>
<div class='card'><h2>Restore</h2><p>From a backup of this TV or another one. Replaces what's on this TV.</p>
<input id='file' type='file' accept='.json,application/json' aria-label='Backup file'>
<button id='restore' class='plain'>Upload and restore</button></div>
<div id='backupMsg' role='status'></div></section>

<section id='t_diagnostics' hidden><h1>Diagnostics</h1>
<p class='desc'>Crash reports and a log of what WorldTV did, to look at or add to a problem report. They stay on the TV until you download them. Details about the TV and the names of channels played are included; stream addresses never are.</p>
<div class='card'>
<button id='export'>Download diagnostics</button><button id='load' class='plain'>Refresh</button><button id='clear' class='plain'>Delete from the TV</button>
<div id='diagMsg' role='status'></div>
<div id='diag' hidden>
<h3>Sessions</h3><p>One for each time WorldTV was opened, newest first. Only the newest 20 sessions and 10 crash reports are kept.</p><div id='sessions'></div>
<h3>This TV</h3><pre id='system' tabindex='0'></pre>
</div></div></section>
</main></div>

<div id='off'><div class='offc'><img src='/worldtv/icon.png' alt='' width='72' height='72'><div class='spin'></div><h2>Reconnecting to the TV…</h2><p role='status'>The TV isn't answering. This page reconnects by itself.</p>
<ol><li>Turn on the TV and open <b>WorldTV</b>.</li><li>Keep WorldTV open: the page works only while it's open.</li><li>Make sure this phone or computer is on the same home network as the TV.</li><li>Still nothing? The TV's address may have changed: on the TV, look in <b>Settings → About &amp; updates → Companion website</b>.</li></ol>
<p id='offt'></p><button id='now'>Try now</button></div></div>
<script>
const $=id=>document.getElementById(id);
const el=(tag,text,cls)=>{const e=document.createElement(tag);if(text!==undefined)e.textContent=text;if(cls)e.className=cls;return e};
const REFUSED='The TV refused. Reload this page and try again.',LOST='No answer from the TV.',FAILED='That did not work.';
async function get(path,msg,options){
 try{const r=await fetch('/worldtv'+path,Object.assign({cache:'no-store'},options,{headers:Object.assign({'X-WorldTV-Page':'1'},options&&options.headers)}));
 if(r.status===403)$(msg).textContent=REFUSED;return r}catch(e){$(msg).textContent=LOST;poll();return null}}
async function ask(path,msg,body){
 const r=await get(path,msg,body&&{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
 if(!r||r.status===403)return null;
 if(!r.ok){$(msg).textContent=FAILED;return null}
 try{return await r.json()}catch(e){$(msg).textContent=LOST;return null}}

// Sections: this page's own, then the app's Settings in the app's order.
let settings=[],shownJson='',revision='',tab='';
function show(){
 const h=decodeURIComponent(location.hash.slice(1));const n=h.startsWith('settings-')?+h.slice(9):-1;
 const t=n>=0?'settings':['backup','diagnostics','stats','library'].includes(h)?h:'channels';
 for(const x of ['channels','settings','backup','diagnostics','stats','library'])$('t_'+x).hidden=x!==t;
 for(const a of $('nav').querySelectorAll('a')){const on=a.hash==='#'+(n>=0?'settings-'+n:t);a.classList.toggle('on',on);if(on){a.setAttribute('aria-current','page');if(h!==tab)a.scrollIntoView({block:'nearest',inline:'center'})}else a.removeAttribute('aria-current')}
 if(h!==tab){window.scrollTo(0,0);$('setMsg').textContent='';if(t==='diagnostics')load();if(t==='stats'||t==='library')snapshot(t)}
 tab=h;if(n>=0)drawSettings(n)}
window.addEventListener('hashchange',show);

function duration(ms){
 const m=Math.floor(ms/60000);
 return m>=60?Math.floor(m/60)+' h '+m%60+' min':m||!ms?m+' min':'<1 min'}
function card(title,rows){
 const box=el('div',undefined,'card');box.append(el('h2',title));
 for(const [label,value] of rows){
  const row=el('div',undefined,'metric');row.append(el('span',label),el('b',value));box.append(row)}
 return box}
function chart(title,series,monthly){
 const box=card(title,[]),bars=el('div',undefined,'chart'),reading=el('div',undefined,'reading');
 bars.setAttribute('role','group');bars.setAttribute('aria-label',title);
 reading.setAttribute('aria-live','polite');
 const peak=Math.max(1,...series.map(([a,b])=>a+b));
 const months='Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec'.split(' ');
 let selected;
 series.forEach(([a,b],i)=>{
  const day=monthly?months[i]:i===13?'Today':i===12?'Yesterday':(13-i)+' days ago';
  const button=el('button'),bar=el('span'),tv='TV '+duration(a),radio='Radio '+duration(b);
  button.type='button';button.setAttribute('aria-label',day+' · '+tv+' · '+radio);
  button.setAttribute('aria-pressed','false');button.tabIndex=-1;
  bar.style.height=100*(a+b)/peak+'%';
  if(a+b)bar.style.background='linear-gradient(to top,#3B82F6 '+100*a/(a+b)+'%,#34D399 0)';
  function select(){
   if(selected===button)return;
   if(selected){selected.setAttribute('aria-pressed','false');selected.tabIndex=-1}
   selected=button;button.setAttribute('aria-pressed','true');button.tabIndex=0;
   reading.replaceChildren(el('b',day),el('span',tv),el('span',radio))}
  button.onclick=button.onfocus=select;
  button.onkeydown=e=>{
   if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;
   e.preventDefault();const next=bars.children[i+(e.key==='ArrowLeft'?-1:1)];if(next){next.click();next.focus()}};
  button.append(bar);bars.append(button);
  if(i===(monthly?new Date().getMonth():series.length-1))select()});
 box.append(bars,reading);return box}
function renderStats(box,d){
 const times=rows=>rows.map(([name,ms])=>[name,duration(ms)]);
 const pair=(a,b)=>{const row=el('div',undefined,'pair');row.append(a,b);box.append(row)};
 function mode(name,m,year){
  const rows=year?[['Total',duration(m.year)]]:[['Total',duration(m.total)],['Last 7 days',duration(m.week)],[name==='TV'?'Channels':'Stations',m.count]];
  const panel=card(name,rows),top=year?m.yearTop:m.top;
  if(top.length)panel.append(card(name==='TV'?'Most watched':'Most played',times(top)));
  return panel}
 pair(mode('TV',d.tv),mode('Radio',d.radio));
 box.append(chart('Last 14 days',d.days,false));
 pair(card('Habits',[['Current streak',d.streak+' days'],['Longest streak',d.best+' days'],['Daily average · active days in last 30',duration(d.average)]]),
 card('Stream failures',d.failures.length?d.failures.map(([n,f,t])=>[n,f+' of '+t]):[['No failures recorded','']]));
 if(d.countries.length){
  const names=typeof Intl.DisplayNames==='function'?new Intl.DisplayNames(['en'],{type:'region'}):null;
  const rows=times(d.countries).map(([c,t],i)=>['#'+(i+1)+' · '+(names&&/^[A-Z]{2}$/.test(c)?names.of(c):c),t]);
  box.append(card('Countries explored · '+rows.length,rows))}
 box.append(el('h2',d.year+' in WorldTV','head'),chart('Month by month',d.months,true));
 const recap=[['Active days',d.active],['Longest streak',d.yearBest+' days']];
 if(d.busiest)recap.push(['Busiest day · '+d.busiest,duration(d.peak)]);
 box.append(card('Year highlights',recap));pair(mode('TV',d.tv,true),mode('Radio',d.radio,true))}
function renderLibrary(box,sections){
 if(!sections.length)box.append(el('p','No groups yet. Recently played is off.'));
 for(const s of sections){
  const block=el('details');block.append(el('summary',s.mode+' · '+s.title+' · '+s.rows.length));
  if(!s.rows.length)block.append(el('p','Nothing here yet.'));
  for(const [name,about] of s.rows)block.append(el('b',name),el('p',about));
  box.append(block)}}
async function snapshot(type){
 const button=$(type==='stats'?'refreshStats':'refreshLibrary'),msg=type+'Msg',box=$(type+'Rows');
 if(button.disabled)return;
 button.disabled=true;$(msg).textContent='Loading…';box.replaceChildren();
 try{const data=await ask('/'+type+'.json',msg);if(!data)return;
  if(type==='stats')renderStats(box,data);else renderLibrary(box,data);
  $(msg).textContent=''}
 catch(e){$(msg).textContent=FAILED}finally{button.disabled=false}}
$('refreshStats').onclick=()=>snapshot('stats');
$('refreshLibrary').onclick=()=>snapshot('library');

async function loadSettings(){
 const d=await ask('/settings.json','setMsg');if(!d)return;
 const j=JSON.stringify(d.sections);if(j===shownJson)return;shownJson=j;settings=d.sections;
 const nav=$('nav');nav.querySelectorAll('.s').forEach(a=>a.remove());
 settings.forEach((s,i)=>{const a=el('a',undefined,'s');a.href='#settings-'+i;a.append(el('i',s.icon),s.title);nav.appendChild(a)});
 show()}
function drawSettings(n){
 const s=settings[n],box=$('setRows');if(!s)return;
 const at=document.activeElement&&document.activeElement.dataset.id;
 $('setTitle').textContent=s.title;box.textContent='';
 s.rows.forEach((r,i)=>{
  if(r.type==='heading'){box.appendChild(el('div',r.title,'head'));return}
  if(r.type==='notes'){const c=el('div',undefined,'card notes');for(const n of r.notes)c.append(el('h2',n[0]),el('p',n[1]));box.appendChild(c);return}
  const row=el('div',undefined,'set'),text=el('div'),b=el('b',r.title);b.id='r'+i;text.append(b,el('p',r.desc));row.appendChild(text);
  let c=null;
  if(r.type==='choice'){
   const onOff=r.options.length===2&&r.options.every(o=>o[0]==='on'||o[0]==='off');
   if(onOff){c=el('input');c.type='checkbox';c.setAttribute('role','switch');c.checked=r.now==='on'}
   else{c=el('select');for(const o of r.options){const e=el('option',o[1]);e.value=o[0];c.appendChild(e)}c.value=r.now;
    if(r.value&&!r.options.some(o=>o[1]===r.value)&&!c.selectedOptions[0].textContent.includes(r.value))text.appendChild(el('p',r.value))}
   c.setAttribute('aria-labelledby','r'+i);
   c.onchange=()=>change('/settings/set',{id:r.id,value:onOff?(c.checked?'on':'off'):c.value})
  }else if(r.type==='action'){
   c=el('button',r.value||(r.onTv?'Open on the TV':r.title),'plain');c.setAttribute('aria-describedby','r'+i);
   if(!r.available)c=null;
   else if(r.id==='Sync with another TV'){
    c.textContent='Find TVs';c.onclick=()=>{location.hash='backup';findTvs()}}
   else c.onclick=()=>{if(r.confirm&&!confirm(r.title+'?'))return;change('/settings/run',{id:r.id},r.onTv?'Carry on on the TV.':'')}
  }
  if(c){c.dataset.id=r.id;row.appendChild(c)}box.appendChild(row);if(c&&at===r.id)c.focus({preventScroll:true})})}
async function change(path,body,done){
 $('setMsg').textContent='';const d=await ask(path,'setMsg',body);
 if(d)$('setMsg').textContent=d.ok?done||'':FAILED;shownJson='';await loadSettings();next=Date.now()+1500}

function syncBusy(busy){
 $('findTvs').disabled=busy;
 for(const button of $('peers').querySelectorAll('button'))button.disabled=busy}
async function findTvs(){
 if($('findTvs').disabled)return;
 syncBusy(true);$('peers').replaceChildren();$('syncMsg').textContent='Looking for other TVs…';
 try{
  const d=await ask('/sync/find','syncMsg',{});if(!d)return;
  if(!d.peers){$('syncMsg').textContent='A search is already running. Try again in a moment.';return}
  $('findTvs').textContent='Scan again';
  $('syncMsg').textContent=d.peers.length?'This TV · '+d.name:'No other TVs found. Open WorldTV on both TVs and scan again.';
  for(const peer of d.peers){
   const row=el('div',undefined,'set'),info=el('div');
   info.append(el('b',peer.name),el('p',[peer.model!==peer.name?peer.model:'',peer.address,peer.groups+' groups'].filter(Boolean).join(' · ')));
   row.append(info);
   for(const direction of ['copy','send']){
    const b=el('button',direction==='copy'?'Copy here':'Send there',direction==='copy'?'plain':'');
    b.onclick=()=>copyTv(d.name,peer,direction);row.append(b)}
   $('peers').append(row)}
 }finally{syncBusy(false)}}
async function copyTv(local,peer,direction){
 const send=direction==='send',here=local+' (this TV)',there=peer.name+' ('+peer.address+')';
 const from=send?here:there,to=send?there:here;
 if(!confirm('Copy from '+from+' to '+to+'? This replaces the settings, groups, own channels and stations, Recent and stats on '+to+'.'))return;
 syncBusy(true);$('cancelSync').hidden=false;$('cancelSync').disabled=false;
 $('syncMsg').textContent='Waiting for '+peer.name+'… Choose Allow or Decline on that TV.';
 try{
  const d=await ask('/sync/copy','syncMsg',{id:peer.id,direction});if(!d)return;
  const messages={done:send?'Setup sent.':'Setup copied. WorldTV is reloading.',declined:'The other TV declined.',
   no_answer:'The other TV did not answer.',busy:'A TV is busy. Try again in a moment.',missing:'Scan again to find this TV.',
   cancelled:'Sync cancelled.',failed:'Could not sync. Make sure WorldTV is open on both TVs.'};
  $('syncMsg').textContent=messages[d.result]||FAILED;
  if(d.result==='done')$('peers').replaceChildren()
 }finally{$('cancelSync').hidden=true;syncBusy(false)}}
$('findTvs').onclick=findTvs;
$('cancelSync').onclick=async()=>{
 $('cancelSync').disabled=true;
 await ask('/sync/cancel','syncMsg',{})};

async function loadMine(){
 const d=await ask('/channels.json','addMsg');if(!d)return;const box=$('mine');box.textContent='';
 for(const [list,title] of [[d.tv,'My channels'],[d.radio,'My stations']]){if(!list.length)continue;
  box.appendChild(el('div',title+' · '+list.length,'head'));
  for(const c of list){const row=el('div',undefined,'set'),text=el('div'),b=el('button','Remove','plain');text.append(el('b',c.name),el('p',c.about));b.setAttribute('aria-label','Remove '+c.name);
   b.onclick=async()=>{if(!confirm('Remove '+c.name+' from the TV?'))return;const r=await ask('/channels/remove','addMsg',{key:c.key});if(r){$('addMsg').textContent=r.ok?'Removed '+c.name+'.':FAILED;loadMine()}};
   row.append(text,b);box.appendChild(row)}}}
const WHY={link:'Enter a link that starts with http:// or https://',read:"The TV couldn't read that link.",file:'No channels were found in that file.'};
async function add(body,button){
 const m=$('addMsg');body.radio=document.querySelector('[name=kind]:checked').value==='radio';body.name=$('name').value;
 button.disabled=true;m.textContent='Adding…';const d=await ask('/channels/add','addMsg',body);button.disabled=false;if(!d)return false;
 m.textContent=d.ok?(d.added===1?'Added '+d.name+'.':'Added '+d.added+(body.radio?' stations.':' channels.')):WHY[d.error]||FAILED;
 if(d.ok){$('name').value='';loadMine()}return d.ok}
$('add').onclick=async()=>{if(await add({link:$('link').value.trim()},$('add')))$('link').value=''};
for(const i of ['link','name'])$(i).onkeydown=e=>{if(e.key==='Enter')$('add').click()};
$('addFile').onclick=async()=>{const f=$('list').files[0];if(!f){$('addMsg').textContent='Choose a playlist file first.';return}
 if(f.size>MAX_BYTES/2){$('addMsg').textContent='That file is too large.';return}
 $('name').value='';if(await add({playlist:await f.text()},$('addFile')))$('list').value=''};

async function download(path,name,msg){$(msg).textContent='Downloading…';const r=await get(path,msg);if(!r||r.status===403)return;
 if(!r.ok){$(msg).textContent=FAILED;return}
 try{const a=el('a');a.href=URL.createObjectURL(await r.blob());a.download=name;document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(a.href),10000);$(msg).textContent='Downloaded.'}catch(e){$(msg).textContent=LOST}}
const day=()=>{const d=new Date(),two=n=>String(n).padStart(2,'0');return d.getFullYear()+'-'+two(d.getMonth()+1)+'-'+two(d.getDate())}; // the date here, not in UTC
$('save').onclick=()=>download('/backup.json','worldtv-backup-'+day()+'.json','backupMsg');
$('export').onclick=()=>download('/diagnostics.txt','worldtv-diagnostics-'+day()+'.txt','diagMsg');
$('restore').onclick=async()=>{const f=$('file').files[0],m=$('backupMsg');if(!f){m.textContent='Choose a backup file first.';return}
 if(f.size>MAX_BYTES){m.textContent='That file is too large to be a WorldTV backup.';return}
 if(!confirm('Replace the setup on the TV with this backup?'))return;m.textContent='Uploading…';
 const r=await get('/restore','backupMsg',{method:'POST',headers:{'Content-Type':'application/json'},body:await f.text()});
 if(r&&r.status!==403)m.textContent=r.ok?'Restored. WorldTV is reloading on the TV.':'That file could not be restored.'};

async function load(){const d=await ask('/diagnostics.json','diagMsg');if(!d)return;
 $('system').textContent=d.system.trim();
 const box=$('sessions');box.textContent='';
 const at=t=>new Date(t).toLocaleString([],{dateStyle:'medium',timeStyle:'short'});
 if(!d.sessions.length)box.appendChild(el('p','Nothing saved.'));
 d.sessions.forEach((s,i)=>{const e=el('details');e.open=i===0;const lines=s.events.trim()?s.events.trim().split(String.fromCharCode(10)).length:0;
  let title=s.start?at(s.start)+' – '+new Date(s.end).toLocaleTimeString([],{timeStyle:'short'})+' · '+lines+(lines===1?' event':' events'):'Earlier crashes';
  const sum=el('summary',title);if(s.crashes.length)sum.appendChild(el('b',' · '+s.crashes.length+(s.crashes.length===1?' crash':' crashes'),'bad'));e.appendChild(sum);
  for(const c of s.crashes){const x=el('details');x.append(el('summary','Crash '+at(c.time)+' · '+c.headline),el('pre',c.text));e.appendChild(x)}
  if(lines){const p=el('pre',s.events.trim());p.tabIndex=0;e.appendChild(p)}
  for(const x of s.exits)e.appendChild(el('pre','Ended: '+x));
  if(s.version)e.appendChild(el('p','WorldTV '+s.version));box.appendChild(e)});
 $('diag').hidden=false;$('diagMsg').textContent=''}
$('load').onclick=load;
$('clear').onclick=async()=>{if(!confirm('Delete the crash reports and the log from the TV?'))return;
 const r=await get('/diagnostics/clear','diagMsg',{method:'POST'});if(r&&r.ok){await load();$('diagMsg').textContent='Deleted.'}};

let offline=false,next=0,polling=false;
async function poll(){if(polling)return;polling=true;const stop=new AbortController(),t=setTimeout(()=>stop.abort(),4000);
 try{const r=await fetch('/worldtv/status',{cache:'no-store',signal:stop.signal});if(!r.ok)throw 0;const v=await r.text();if(offline){location.reload();return}
  // Something changed on the TV. An open list here isn't redrawn under the finger.
  if(v!==revision&&document.activeElement.tagName!=='SELECT'){revision=v;loadSettings();loadMine()}}
 catch(e){offline=true;document.body.classList.add('off')}finally{clearTimeout(t);polling=false;next=Date.now()+5000}}
setInterval(()=>{if(document.hidden)return;const left=Math.max(0,Math.ceil((next-Date.now())/1000));$('offt').textContent=polling||!left?'Trying to connect…':'Trying again in '+left+' s';if(!left)poll()},500);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)poll()});$('now').onclick=poll;
show();poll();
</script></body></html>
""".replace("MAX_BYTES", String.valueOf(BackupServer.MAX_BODY_BYTES));
}
