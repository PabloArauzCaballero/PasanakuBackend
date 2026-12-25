// uso: node webs.cjs <TMP> <carpeta de capturas> <back|portal>
const {chromium}=require('playwright'),fs=require('fs'),crypto=require('crypto');
const [,,T,CAP,CUAL]=process.argv, S=T+'/secretos-t2/', lee=f=>fs.readFileSync(S+f,'utf8').trim();
const b32=s=>{let b='';for(const c of s.replace(/=/g,''))b+='ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'.indexOf(c).toString(2).padStart(5,'0');return Buffer.from(b.match(/.{8}/g).map(x=>parseInt(x,2)))};
const totp=async s=>{const m=S+'paso-'+crypto.createHash('sha256').update(s).digest('hex').slice(0,12);let u=fs.existsSync(m)?+fs.readFileSync(m,'utf8'):0;
 while(Math.floor(Date.now()/30000)<=u)await new Promise(r=>setTimeout(r,300));const p=Math.floor(Date.now()/30000);fs.writeFileSync(m,String(p));
 const b=Buffer.alloc(8);b.writeBigUInt64BE(BigInt(p));const h=crypto.createHmac('sha1',b32(s)).update(b).digest(),o=h[19]&15;return String((h.readUInt32BE(o)&0x7fffffff)%1e6).padStart(6,'0')};
const E=JSON.parse(fs.readFileSync(T+'/t2-estado.json')),clave=lee('clave_dev');
const OPS=JSON.parse(process.env.OPS||'{}');
const RUT={back:{admin1:['/tablero','/sistemas/proveedores','/sistemas/operaciones','/configuracion/tarifario','/enlaces'],soporte:['/soporte/tickets','/operacion/reclamos'],contable:['/contabilidad','/contabilidad/asientos','/contabilidad/control'],carga:['/publicidad/socios','/publicidad/anunciantes','/publicidad/campanas'],modera:['/publicidad/moderacion','/publicidad/chat'],tesoreria:['/operacion/recargas','/operacion/entregas','/operacion/custodia']},
 portal:{dueno:['/analitica','/productos','/ventas','/billetera','/retirar','/chats','/sucursales','/usuarios','/perfil'],cajero:['/ventas','/billetera','/usuarios']}}[CUAL];
(async()=>{const b=await chromium.launch();const base='http://127.0.0.1:'+(CUAL==='back'?4300:4301);
for(const [q,rutas] of Object.entries(RUT)){const x=await b.newContext({viewport:{width:1280,height:800},locale:'es-BO'});const p=await x.newPage();let mal=[];
 p.on('console',m=>{if(m.type()==='error')mal.push('consola '+m.text().slice(0,140))});p.on('pageerror',e=>mal.push('excepcion '+String(e).slice(0,160)));
 p.on('response',async r=>{if(r.status()>=400&&r.url().includes('/api/')){let c='';try{c=(await r.json()).codigo||''}catch{};mal.push(`${r.request().method()} ${new URL(r.url()).pathname.replace(/[0-9a-f-]{36}/g,'{id}')} ${r.status()} ${c}`)}});
 try{await p.goto(base+'/ingreso');const sem=CUAL==='back'?lee(`op-${q}-totp`):E[q].sem;
  if(CUAL==='back'){await p.getByLabel('Correo o teléfono').fill(OPS[q]);await p.getByLabel('Contraseña',{exact:true}).fill(clave)}
  else{await p.getByLabel('Correo').fill(E[q].correo);await p.getByLabel('Clave',{exact:true}).fill(clave)}
  await p.getByRole('button',{name:'Continuar'}).click();
  const otp=p.getByLabel(CUAL==='back'?/Código (de verificación|del autenticador|del correo)/:/Código de 6 dígitos/).first();await otp.waitFor({timeout:15000});await otp.fill(await totp(sem));
  await p.waitForURL(u=>!u.pathname.includes('ingreso'),{timeout:20000});await p.waitForLoadState('networkidle',{timeout:10000}).catch(()=>{});
  if(CUAL==='portal'&&await p.getByText('¿Con qué negocio vas a trabajar?').count()){await p.locator('main button, main a').filter({hasText:'Negocio Sintetico'}).first().click();await p.waitForLoadState('networkidle').catch(()=>{});console.log('elige negocio ->',new URL(p.url()).pathname)}
  console.log(`\n## ${q}: ingresa -> ${new URL(p.url()).pathname}; ingreso: ${[...new Set(mal)].join(' ; ')||'limpio'}`);
 }catch(e){await p.screenshot({path:`${CAP}/${CUAL}-${q}-falla.png`});console.log(`\n## ${q}: NO INGRESA ${String(e).split('\n')[0]} ; ${[...new Set(mal)].join(' ; ')}`);await x.close();continue}
 if(CUAL==='back'){ // todo lo que el menu le ofrece a ese rol, ademas de la lista
  for(const g of await p.locator('nav button[aria-expanded=false], aside button[aria-expanded=false]').all())await g.click({timeout:1500}).catch(()=>{});
  const del=await p.locator('nav a[href^="/"], aside a[href^="/"]').evaluateAll(l=>l.map(a=>a.getAttribute('href').split('?')[0]));for(const h of del)if(!rutas.includes(h)&&h!=='/')rutas.push(h)}
 for(const r of rutas){mal=[];const t=Date.now();await p.evaluate(u=>{history.pushState({},'',u);dispatchEvent(new PopStateEvent('popstate',{state:{}}))},r);
  await p.waitForLoadState('networkidle',{timeout:10000}).catch(()=>{});await p.waitForTimeout(700);const f=new URL(p.url()).pathname;
  const h=(await p.locator('h1').allInnerTexts()).join('/').slice(0,60),al=(await p.locator('[role=alert]').allInnerTexts()).join(' / ').replace(/\s+/g,' ').slice(0,160);
  await p.screenshot({path:`${CAP}/${CUAL}-${q}${r.replace(/\//g,'_')}.png`});
  console.log(`${r} -> ${f} [${h}] ${Date.now()-t}ms ${al?'ALERTA: '+al:''} ${[...new Set(mal)].join(' ; ')}`)}
 await x.close()}await b.close()})().catch(e=>{console.error(e);process.exit(1)})
