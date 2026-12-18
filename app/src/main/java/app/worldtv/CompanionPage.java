package app.worldtv;

/**
 * The companion website: settings, your own channels, backup, restore and diagnostics, for a phone or computer on
 * the home network. The settings are drawn from SettingsModel, so they are always laid out like the app's.
 */
final class CompanionPage {
    private CompanionPage() {}

    static final String HTML = colours("""
<!doctype html><html lang='en'><head><meta charset='utf-8'>
<meta name='viewport' content='width=device-width,initial-scale=1'>
<meta name='theme-color' content='#0E1012'><title>WorldTV</title>
<link rel='icon' type='image/png' href='/worldtv/icon.png'><link rel='apple-touch-icon' href='/worldtv/icon.png'>
<style>
:root{--bg:#0E1012;--panel:#0A0C0D;--field:#121518;--ink:#0B0D0E;--card:#1B1F22;--card2:#2A3035;--line:#262C31;--text:#F2F4F5;--muted:#9AA3A8;--acc:ACCENT_COLOR;--btn:BUTTON_COLOR;--bad:#FF6B6B;--inset:#15191C;--soft:#CFD6DA;--bar:#3A4248}
html{overflow-y:scroll;scrollbar-color:var(--bar) var(--bg)}
*{box-sizing:border-box}[hidden]{display:none!important}
body{margin:0;font:16px/1.45 system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;color:var(--text);background:var(--bg);background:linear-gradient(90deg,var(--panel) max(270px,calc(50% - 320px)),var(--bg) 0)}
.app{display:grid;grid-template-columns:270px minmax(0,1fr);max-width:1180px;margin:0 auto;min-height:100vh}
aside{position:sticky;top:0;align-self:start;height:100vh;overflow:hidden auto;scrollbar-width:thin;padding:26px 18px 20px 26px}
.brand{display:flex;align-items:center;gap:12px}.brand>div{min-width:0}.brand b{font-size:24px}.brand small{display:block;color:var(--muted);font-size:12px;overflow-wrap:anywhere}
.logo{width:44px;height:44px;border-radius:12px;flex:none;display:block}
.hint{color:var(--muted);font-size:13px;margin:8px 0 16px;display:flex;align-items:center;gap:6px}.dot{width:8px;height:8px;border-radius:50%;background:var(--acc)}
svg{width:1.25em;height:1.25em;fill:currentColor;vertical-align:-.27em}
nav{display:flex;flex-direction:column;gap:4px}
nav a{display:flex;align-items:center;gap:12px;padding:9px 14px;border-radius:12px;border:2px solid transparent;color:var(--text);text-decoration:none;font-weight:700;font-size:17px}
nav a i{font-style:normal;width:24px;height:24px;flex:none}nav a i svg{width:100%;height:100%;display:block}
nav a:hover{background:var(--card2)}nav a.on{background:var(--card);color:var(--acc)}nav a:focus-visible{background:var(--btn);color:var(--text);outline:none}
nav span{font-size:11px;font-weight:700;letter-spacing:.12em;text-transform:uppercase;color:var(--muted);padding:14px 14px 2px}
main{padding:26px 30px 80px;min-width:0;max-width:820px}
h1{color:var(--acc);font-size:30px;margin:4px 0 6px}h2{margin:0 0 2px;font-size:18px}h3{margin:20px 0 6px;font-size:16px}
p{color:var(--muted);margin:0 0 10px;font-size:15px}.desc{margin:0 0 6px}
.grp{color:var(--muted);font-weight:700;font-size:13px;letter-spacing:1.4px;text-transform:uppercase;margin:24px 4px 8px}
.card{background:var(--card);border:2px solid transparent;border-radius:14px;padding:16px 20px 18px;margin-top:10px}.card:focus-within{border-color:var(--acc)}.card>:last-child{margin-bottom:0}.card .card{padding:0;margin-top:16px}
.hrow{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:10px 0;border-top:1px solid var(--line);overflow-wrap:anywhere}.hrow:first-child,h2+.hrow{border-top:0}.hrow:first-child{padding-top:0}.hrow:last-child{padding-bottom:0}.hrow>div{min-width:0;flex:1}.hrow p{margin:2px 0 0;font-size:14px}.hrow button{margin:0;flex:none}.hrow>b{flex:none;font-variant-numeric:tabular-nums}
.item{margin-top:16px}.item:first-child{margin-top:4px}.item p{margin:0 0 2px;font-size:13px}.item select{margin-top:4px}.item button{margin:8px 0 0}
label.item{display:flex;align-items:flex-start;gap:12px;font-size:16px;line-height:24px;cursor:pointer}label.item p{margin-top:2px;line-height:1.4}
input[type=checkbox],input[type=radio]{flex:none;width:22px;height:22px;margin:1px 0 0;accent-color:var(--acc);cursor:pointer}
.lbl{display:block;margin:14px 0 6px;color:var(--muted);font-size:14px;font-weight:600}.item .lbl{margin:0 0 2px}
input[type=text],input[type=url],select{width:100%;font:inherit;font-size:17px;padding:12px 14px;border-radius:10px;border:1px solid var(--line);background:var(--field);color:var(--text);outline:none}
input[type=text]:focus,input[type=url]:focus,select:focus{border-color:var(--acc)}
input[type=file]{font-size:16px;color:var(--text);padding:6px 0;max-width:100%;display:block}
input[type=file]::file-selector-button{font:inherit;font-weight:700;padding:11px 16px;margin-right:14px;border:0;border-radius:10px;background:var(--btn);color:var(--text);cursor:pointer}
button{display:inline-flex;align-items:center;justify-content:center;gap:6px;font:inherit;font-weight:700;padding:11px 16px;border-radius:10px;border:2px solid transparent;margin:12px 8px 0 0;background:var(--btn);color:var(--text);cursor:pointer}
button.plain{background:var(--card2);color:var(--text)}button:hover{border-color:var(--acc)}button:disabled{opacity:.4;cursor:default;border-color:transparent}
:focus-visible{outline:2px solid var(--acc);outline-offset:2px}
.seg{display:flex;flex-wrap:wrap;gap:8px 20px;margin:0 0 4px;border:0;padding:0}.seg label{display:flex;gap:10px;line-height:24px;cursor:pointer}
pre{background:var(--ink);padding:10px;margin:0;border-radius:8px;font-size:12px;white-space:pre-wrap;overflow-wrap:anywhere;max-height:420px;overflow:auto}
details{margin-top:10px;background:var(--inset);border-radius:10px;padding:12px 14px}summary{cursor:pointer;font-weight:700;color:var(--acc);overflow-wrap:anywhere}details pre{margin-top:8px}
details>b{display:block;margin-top:8px}.bad{color:var(--bad)}#sessions pre{margin:8px 0 0}
[role=status]{font-size:14px;color:var(--acc);min-height:21px;margin-top:8px}[role=status]:empty{min-height:0;margin:0}
#off{position:fixed;inset:0;z-index:30;background:var(--bg);display:none;align-items:center;justify-content:center;padding:24px;overflow:auto}body.off{overflow:hidden}body.off #off{display:flex}body.off .dot{background:var(--bad)}
.offc{max-width:440px;text-align:center}.offc h2{font-size:22px;margin:18px 0 6px}.offc ol{text-align:left;color:var(--soft);padding-left:22px;margin:18px 0}.offc li{margin:8px 0}
.offc img{display:block;margin:0 auto 18px;border-radius:15px}.spin{width:44px;height:44px;margin:0 auto;border-radius:50%;border:4px solid var(--card2);border-top-color:var(--acc);animation:sp 1s linear infinite}@keyframes sp{to{transform:rotate(360deg)}}@media(prefers-reduced-motion:reduce){.spin{animation-duration:4s}}
.pair{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(275px,100%),1fr));gap:0 12px}
.plot{display:flex;gap:8px;margin:14px 0 4px}
.scale{display:flex;flex-direction:column;justify-content:space-between;height:144px;margin:-7px 0;font-size:12px;line-height:14px;color:var(--muted);text-align:right;font-variant-numeric:tabular-nums;white-space:nowrap}
.chart{flex:1;min-width:0;display:flex;height:130px;border-bottom:1px solid var(--line);background:linear-gradient(var(--line) 1px,transparent 1px) 0 0/100% 25%}
.chart>div{flex:1;min-width:0;display:flex;justify-content:center;align-items:end;padding:0 2px;border-radius:8px}
.chart>div.now{background:var(--field);box-shadow:inset 0 0 0 1px var(--acc)}
.chart span{width:100%;max-width:22px;min-height:2px;background:var(--card2);border-radius:3px}
.reading{display:flex;gap:4px 12px;flex-wrap:wrap;font-size:14px;font-variant-numeric:tabular-nums}
.reading span:first-of-type{color:var(--acc)}.reading span:last-of-type{color:RADIO_COLOR}
#peers .hrow{flex-wrap:wrap;gap:8px}#peers .hrow>div{flex-basis:180px}
@media(max-width:820px){body{background:var(--bg)}.app{display:block}aside{height:auto;z-index:5;background:var(--bg);background:color-mix(in srgb,var(--bg) 94%,transparent);backdrop-filter:blur(10px);-webkit-backdrop-filter:blur(10px);padding:14px 16px 10px;border-bottom:1px solid var(--line)}
.brand b{font-size:20px}.hint{margin:4px 0 8px}nav{flex-direction:row;align-items:center;overflow-x:auto;scrollbar-width:none}nav::-webkit-scrollbar{display:none}nav span{padding:0 8px}
nav a{flex:none;padding:8px 12px;font-size:15px;gap:6px}nav a i{width:20px;height:20px}main{padding:12px 16px 70px}h1{font-size:26px}}
</style></head><body>
<div class='app'><aside><div class='brand'><img class='logo' src='/worldtv/icon.png' alt=''><div><b>WorldTV</b><small id='tvName'></small><small id='tvModel'></small></div></div>
<div class='hint'><i class='dot'></i>Connected</div>
<nav id='nav'><a href='#channels'><i>➕</i>Add channels</a><a href='#library'><i>📁</i>Groups &amp; Recent</a><a href='#backup'><i>💾</i>Backup &amp; sync</a><a href='#diagnostics'><i>🩺</i>Diagnostics</a><a href='#stats'><i>📊</i>Stats</a><span>Settings</span></nav></aside><main>

<section id='t_channels' hidden><h1>Add channels</h1><p class='desc'>Add your own TV channels and radio stations. They appear in My channels and My stations on the TV.</p>
<div class='card'><fieldset class='seg' aria-label='What to add'><label><input type='radio' name='kind' value='tv' checked> TV channel</label><label><input type='radio' name='kind' value='radio'> Radio station</label></fieldset>
<label class='lbl' for='link'>Link</label><input id='link' type='url' placeholder='https://…' autocomplete='off' autocapitalize='none' spellcheck='false'>
<p style='margin-top:6px'>A stream link, or a link to an .m3u or .pls playlist to add many at once.</p>
<label class='lbl' for='name'>Name (optional)</label><input id='name' type='text' maxlength='120' autocomplete='off'>
<button id='add'>Add</button>
<h3>Or from a playlist file</h3>
<input id='list' type='file' accept='.m3u,.pls,.txt,audio/x-mpegurl,audio/x-scpls' aria-label='Playlist file'>
<button id='addFile' class='plain'>Add everything in the file</button>
<div id='addMsg' role='status'></div></div>
<div id='mine'></div></section>

<section id='t_stats' hidden><button class='plain' style='float:right;margin:4px 0 0' id='refreshStats'>Refresh</button>
<h1>Stats</h1><p>Viewing and listening on this TV</p><div id='statsMsg' role='status'></div><div id='statsRows'></div></section>
<section id='t_library' hidden><button class='plain' style='float:right;margin:4px 0 0' id='refreshLibrary'>Refresh</button>
<h1>Groups &amp; Recent</h1><p>Saved channels and stations on this TV</p><div id='libraryMsg' role='status'></div><div id='libraryRows'></div></section>
<section id='t_settings' hidden><h1 id='setTitle'></h1><div id='setRows'></div><div id='setMsg' role='status'></div></section>

<section id='t_backup' hidden><h1>Backup &amp; sync</h1>
<div class='grp'>Sync with another TV</div>
<div class='card' id='syncBox'><h2>Other TVs on your home network</h2>
<p>Open WorldTV on the other TV on your home network. Choose which setup to keep, then select Allow on the other TV.</p>
<button id='findTvs'>Find TVs</button><button class='plain' id='cancelSync' hidden>Cancel</button>
<div id='syncMsg' role='status'></div><div id='peers'></div></div>
<div class='grp'>Save</div>
<div class='card'><h2>Download a backup</h2><p>Settings, groups, your own channels and stations, Recent and stats. Keep the file somewhere safe. It includes your own channels' links and what was watched.</p>
<button id='save'>Download backup</button></div>
<div class='grp'>Restore</div>
<div class='card'><h2>Restore a backup</h2><p>From a backup of this TV or another one. Replaces what's on this TV.</p>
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
// The TV writes its icons as emojis: each is drawn as the TV's own picture for it, in the text's colour.
const ICONS=ICON_TABLE,EMOJI=new RegExp('('+Object.keys(ICONS).join('|')+')\\uFE0F?');
const svg=(tag,set)=>{const e=document.createElementNS('http://www.w3.org/2000/svg',tag);for(const k in set)e.setAttribute(k,set[k]);return e};
const icon=emoji=>{const e=svg('svg',{viewBox:'0 0 24 24','aria-hidden':'true'});e.append(svg('path',{d:ICONS[emoji]}));return e};
const put=(e,text)=>e.replaceChildren(...String(text??'').split(EMOJI).map((part,i)=>i%2?icon(part):part));
const el=(tag,text,cls)=>{const e=document.createElement(tag);if(text!==undefined)put(e,text);if(cls)e.className=cls;return e};
for(const i of document.querySelectorAll('nav i'))put(i,i.textContent);
const REFUSED='The TV refused. Reload this page and try again.',LOST='No answer from the TV.',FAILED='That did not work.';
async function get(path,msg,options){
 try{const r=await fetch('/worldtv'+path,Object.assign({cache:'no-store'},options,{headers:Object.assign({'X-WorldTV-Page':'1'},options&&options.headers)}));
 if(r.status===403)$(msg).textContent=REFUSED;return r}catch(e){$(msg).textContent=LOST;poll();return null}}
async function ask(path,msg,body,signal){
 const r=await get(path,msg,body?{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}:{signal});
 if(!r||r.status===403)return null;
 if(!r.ok){$(msg).textContent=FAILED;return null}
 try{const data=await r.json();
  if(signal&&[FAILED,LOST,REFUSED].includes($(msg).textContent))$(msg).textContent='';
  return data}catch(e){$(msg).textContent=LOST;return null}}

// Sections: this page's own, then the app's Settings in the app's order.
let settings=[],tab='';
// Each part's revision on the TV, as last fetched, and what is drawn of it: a part is fetched only when its
// revision moves, and drawn again only when it differs.
const revision={settings:'',channels:''},drawn={};
function differs(part,data){const j=JSON.stringify(data);if(drawn[part]===j)return false;drawn[part]=j;return true}
function show(){
 const h=decodeURIComponent(location.hash.slice(1));const n=h.startsWith('settings-')?+h.slice(9):-1;
 const t=n>=0?'settings':['backup','diagnostics','stats','library'].includes(h)?h:'channels';
 for(const x of ['channels','settings','backup','diagnostics','stats','library'])$('t_'+x).hidden=x!==t;
 for(const a of $('nav').querySelectorAll('a')){const on=a.hash==='#'+(n>=0?'settings-'+n:t),was=a.classList.contains('on');a.classList.toggle('on',on);if(on){a.setAttribute('aria-current','page');if(!was)a.scrollIntoView({block:'nearest',inline:'center'})}else a.removeAttribute('aria-current')}
 if(h!==tab){window.scrollTo(0,0);$('setMsg').textContent='';if(t==='diagnostics')load();if(t==='stats'||t==='library')snapshot(t)}
 tab=h;if(n>=0)drawSettings(n)}
window.addEventListener('hashchange',show);

function duration(ms){
 const m=Math.floor(ms/60000);
 return m>=60?Math.floor(m/60)+' h '+m%60+' min':m||!ms?m+' min':'<1 min'}
function days(n){return n+(n===1?' day':' days')} // as the app says it: "1 day"
function card(title,rows){
 const box=el('div',undefined,'card');box.append(el('h2',title));
 for(const [label,value] of rows){
  const row=el('div',undefined,'hrow');row.append(el('span',label),el('b',value));box.append(row)}
 return box}
function chart(title,{bars:series,step},monthly){
 // Only to read, as in the app (owner, 2026-12-17): the bars can't be chosen; under them, today's (or this month's) time.
 // Beside them, a time scale in the app's steps (owner, 2026-12-17: without one, a bar's height said nothing).
 const box=card(title,[]),plot=el('div',undefined,'plot'),scale=el('div',undefined,'scale'),bars=el('div',undefined,'chart'),reading=el('div',undefined,'reading');
 bars.setAttribute('role','group');bars.setAttribute('aria-label',title);scale.setAttribute('aria-hidden','true');
 const marks=Math.max(1,Math.ceil(Math.max(...series.map(([a,b])=>a+b))/step)),peak=marks*step;
 for(let i=marks;i>=0;i--){const m=i*step/60000;scale.append(el('span',!m?'0':m%60?duration(i*step):m/60+' h'))}
 bars.style.backgroundSize='100% '+100/marks+'%';
 const months='Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec'.split(' ');
 const now=monthly?new Date().getMonth():series.length-1;
 series.forEach(([a,b],i)=>{
  const day=monthly?months[i]:i===13?'Today':i===12?'Yesterday':(13-i)+' days ago';
  const col=el('div',undefined,i===now?'now':undefined),bar=el('span'),tv='TV '+duration(a),radio='Radio '+duration(b);
  col.setAttribute('role','img');col.setAttribute('aria-label',day+' · '+tv+' · '+radio);
  bar.style.height=100*(a+b)/peak+'%';
  if(a+b)bar.style.background='linear-gradient(to top,var(--acc) '+100*a/(a+b)+'%,RADIO_COLOR 0)';
  col.append(bar);bars.append(col);
  if(i===now)reading.append(el('b',day),el('span',tv),el('span',radio))});
 plot.append(scale,bars);box.append(plot,reading);return box}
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
 pair(card('Habits',[['Current streak',days(d.streak)],['Longest streak',days(d.best)],['Daily average · active days in last 30',duration(d.average)]]),
 card('Stream failures',d.failures.length?d.failures.map(([n,f,t])=>[n,f+' of '+t]):[['No failures recorded','']]));
 const u=[['Today',d.data.today],['Last 7 days',d.data.week],['This month',d.data.month],['Total',d.data.total]];
 if(d.data.split)u.push(['TV / Radio',d.data.split]);
 box.append(card('Data used',u)); // after Habits, as in the app
 if(d.countries.length){
  const names=typeof Intl.DisplayNames==='function'?new Intl.DisplayNames(['en'],{type:'region'}):null;
  const rows=times(d.countries).map(([c,t],i)=>['#'+(i+1)+' · '+(names&&/^[A-Z]{2}$/.test(c)?names.of(c):c),t]);
  box.append(card('Countries explored · '+rows.length,rows))}
 box.append(el('h2',d.year+' in WorldTV','grp'),chart('Month by month',d.months,true));
 const recap=[['Data used',d.data.year],['Active days',d.active],['Longest streak',days(d.yearBest)]]; // as in the app's recap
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

async function loadSettings(signal){
 const d=await ask('/settings.json','setMsg',null,signal);if(!d)return;
 revision.settings=String(d.rev);showTv(d.tv);
 if(!differs('settings',d.sections))return;settings=d.sections;
 // The TV's language, for its letters, capitals and reading aloud; the rest of the page is English.
 $('t_settings').lang=d.lang;
 const nav=$('nav'),from=document.activeElement,at=from&&from.classList.contains('s')&&nav.contains(from)&&from.hash;
 nav.querySelectorAll('.s').forEach(a=>a.remove());
 settings.forEach((s,i)=>{const a=el('a',undefined,'s');a.href='#settings-'+i;a.lang=d.lang;a.append(el('i',s.icon),s.title);nav.appendChild(a);if(a.hash===at)a.focus({preventScroll:true})});
 show()}
// The TV this page belongs to, beside the name, as on Rewind's website.
function showTv(tv){
 if(!tv)return;
 put($('tvName'),'📺 '+tv.name);
 $('tvModel').textContent=tv.model+(tv.ip?' · '+tv.ip:'');
 document.title='WorldTV · '+tv.name}
function drawSettings(n){
 const s=settings[n],box=$('setRows');if(!s)return;
 const at=document.activeElement&&document.activeElement.dataset.id;
 $('setTitle').textContent=s.title;box.textContent='';
 let card=null;
 s.rows.forEach((r,i)=>{
  if(r.type==='heading'){box.appendChild(el('div',r.title,'grp'));card=null;return}
  if(r.type==='notes'){card=null;const c=el('div',undefined,'card');for(const n of r.notes){const d=el('div',undefined,'item');d.append(el('h2',n[0]),el('p',n[1]));c.append(d)}box.appendChild(c);return}
  // The rows under a heading share a card.
  if(!card)card=box.appendChild(el('div',undefined,'card'));
  const about=el('p',r.desc),id='r'+i;let row,c=null;
  if(r.type==='choice'){
   const set=value=>change('/settings/set',{id:r.id,value});
   if(r.options.length===2&&r.options.every(o=>o[0]==='on'||o[0]==='off')){
    row=el('label',undefined,'item');c=el('input');c.type='checkbox';c.checked=r.now==='on';c.onchange=()=>set(c.checked?'on':'off');
    const text=el('div',r.title);text.append(about);row.append(c,text)
   }else{
    row=el('div',undefined,'item');c=el('select');c.id=id;for(const o of r.options){const e=el('option',o[1]);e.value=o[0];c.appendChild(e)}c.value=r.now;c.onchange=()=>set(c.value);
    const name=el('label',r.title,'lbl');name.htmlFor=id;row.append(name,about);
    if(r.value&&!r.options.some(o=>o[1]===r.value)&&!c.selectedOptions[0].textContent.includes(r.value))row.append(el('p',r.value));
    row.append(c)}
  }else{
   row=el('div',undefined,'item');const name=el('b',r.title);name.id=id;row.append(name,about);
   if(r.type==='action'&&r.available){
    c=el('button',r.value||(r.onTv?'Open on the TV':r.title),'plain');c.setAttribute('aria-describedby',id);
    if(r.id==='Sync with another TV'){c.textContent='Find TVs';c.onclick=()=>{location.hash='backup';findTvs()}}
    else c.onclick=()=>{if(r.confirm&&!confirm(r.title+'?'))return;change('/settings/run',{id:r.id},r.onTv?'Carry on on the TV.':'')};
    row.append(c)}}
  if(c)c.dataset.id=r.id;card.appendChild(row);if(c&&at===r.id)c.focus({preventScroll:true})})}
async function change(path,body,done){
 $('setMsg').textContent='';const d=await ask(path,'setMsg',body);
 if(d)$('setMsg').textContent=d.ok?done||'':FAILED;drawn.settings='';await loadSettings();next=Date.now()+1500}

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
   const row=el('div',undefined,'hrow'),info=el('div');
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

async function loadMine(signal){
 const d=await ask('/channels.json','addMsg',null,signal);if(!d)return;revision.channels=String(d.rev);
 if(!differs('channels',[d.tv,d.radio]))return;const box=$('mine');box.textContent='';
 for(const [list,title] of [[d.tv,'My channels'],[d.radio,'My stations']]){if(!list.length)continue;
  box.appendChild(el('div',title+' · '+list.length,'grp'));
  const all=box.appendChild(el('div',undefined,'card'));
  for(const c of list){const row=el('div',undefined,'hrow'),text=el('div'),b=el('button','Remove','plain');text.append(el('b',c.name),el('p',c.about));b.setAttribute('aria-label','Remove '+c.name);
   b.onclick=async()=>{if(!confirm('Remove '+c.name+' from the TV?'))return;const r=await ask('/channels/remove','addMsg',{key:c.key});if(r){$('addMsg').textContent=r.ok?'Removed '+c.name+'.':FAILED;loadMine()}};
   row.append(text,b);all.appendChild(row)}}}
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
 if(!r.ok){$(msg).textContent=r.status===413?'Backup exceeds the restore limit. Reduce the saved data and try again.':FAILED;return}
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
 try{const r=await fetch('/worldtv/status',{cache:'no-store',signal:stop.signal});if(!r.ok)throw 0;const [s,c]=(await r.text()).split(' ');if(offline){location.reload();return}
  // Something changed on the TV: only that part is fetched. An open list here isn't redrawn under the finger.
  // Only successful loads advance revisions. Keep this poll active until both reads finish or time out.
  await Promise.all([s!==revision.settings&&document.activeElement.tagName!=='SELECT'&&loadSettings(stop.signal),
                     c!==revision.channels&&loadMine(stop.signal)])}
 catch(e){offline=true;document.body.classList.add('off')}finally{clearTimeout(t);polling=false;next=Date.now()+5000}}
setInterval(()=>{if(document.hidden)return;const left=Math.max(0,Math.ceil((next-Date.now())/1000));
 if(offline){const t=polling||!left?'Trying to connect…':'Trying again in '+left+' s';if($('offt').textContent!==t)$('offt').textContent=t}
 if(!left)poll()},500);
document.addEventListener('visibilitychange',()=>{if(!document.hidden)poll()});$('now').onclick=poll;
show();poll();
</script></body></html>
""").replace("MAX_BYTES", String.valueOf(BackupServer.MAX_BODY_BYTES))
            // Its own menu's, the TV's name's, Settings' sections' and, in what it says about channels, 📁 and 🔒.
            .replace("ICON_TABLE", Icons.script("➕📁💾🩺📊📺🌐🚀🔎🎬ℹ🔒"));

    /**
     * The highlights are the app's blue, and so are the buttons, as its chosen pills (owner, 2026-12-17, after 1.4.0);
     * TV and radio in the charts are coloured as in the app's Stats. The rest of the look (the near-black surfaces,
     * type, sizes and layout) is that of Rewind's website. Each colour is named once, in :root.
     */
    private static String colours(String page) {
        return page.replace("ACCENT_COLOR", Palette.css(Palette.ACCENT)).replace("BUTTON_COLOR", Palette.css(Palette.PILL_ON))
                .replace("RADIO_COLOR", Palette.css(Palette.RADIO));
    }
}
