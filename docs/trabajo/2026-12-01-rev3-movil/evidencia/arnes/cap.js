const L=require('./lib'),D=require('./doble');
const OUT='/tmp/claude-0/rev3/capturas/';
const alto=w=> w===768?1024:(w===1280?800:800);
const lote=require(process.argv[2]);
(async()=>{ const {chromium}=require('playwright'); const b=await chromium.launch();
 for (const c of lote){
  const ctx=await b.newContext({viewport:{width:390,height:844},deviceScaleFactor:1,storageState:'/tmp/claude-0/rev3/arnes/state.json'});
  const p=await ctx.newPage(); p._errs=[];p._reqs=[];
  p.on('console',m=>{if(m.type()==='error')p._errs.push(m.text());}); p.on('pageerror',e=>p._errs.push('PAGEERROR '+e.message));
  p.on('response',r=>{ if(r.url().includes('/api/v1/')) p._reqs.push(`${r.status()} ${r.request().method()} ${r.url().replace(/^.*\/api\/v1/,'')}`); });
  if (c.escala) await ctx.addInitScript(e=>{document.addEventListener('DOMContentLoaded',()=>{document.documentElement.style.fontSize=e;});}, c.escala);
  await D.instalar(p,c.esc||{});
  await p.goto('http://localhost:8090/'); await p.waitForTimeout(5500); await L.sem(p);
  await p.getByRole('button',{name:'Dejar el tutorial'}).last().click({timeout:2500}).catch(()=>{});
  if (c.ruta) { await p.evaluate(r=>{location.hash=r}, c.ruta); }
  await p.waitForTimeout(c.espera||3500);
  if (c.acc) { try { await eval('(async()=>{'+c.acc+'})()'); } catch(e){ console.log(c.nombre,'ACC-ERROR',e.message.split('\n')[0]); } }
  for (const t of (c.temas||['light','dark'])){ await p.emulateMedia({colorScheme:t});
   for (const w of (c.anchos||[360,390,768,1280])){ await p.setViewportSize({width:w,height:alto(w)}); await p.waitForTimeout(w>=768?2500:1200);
    await p.screenshot({path:`${OUT}${c.nombre}-${w}-${t}.png`}); if (c.full) await p.screenshot({path:`${OUT}${c.nombre}-${w}-${t}-completa.png`,fullPage:true}); } }
  if (c.arbol) { await L.sem(p); console.log('--- arbol',c.nombre); console.log((await L.tree(p)).split('\n').slice(0,60).join('\n')); }
  console.log(c.nombre,'| consola:',p._errs.filter(e=>!/404 \(Not Found\)/.test(e)).join(' || ')||'sin errores','| red:',p._reqs.filter(x=>!/^2/.test(x)).join('; ')||'todo 2xx','| posts:',JSON.stringify(p._posts||[]));
  await ctx.close(); }
 await b.close(); })();
