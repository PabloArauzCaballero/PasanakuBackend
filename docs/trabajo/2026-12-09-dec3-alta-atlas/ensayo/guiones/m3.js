const {abrir,texto,entrar,resumen}=require('./lib2'); const fs=require('fs');
const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
const clave=JSON.parse(fs.readFileSync('/tmp/ensayo-ejec4/operadores.json')).clave; const out=[]; const t0=Date.now();
const log=s=>{const l=`[${String(Math.round((Date.now()-t0)/1000)).padStart(4)} s] ${s}`;out.push(l);fs.writeFileSync(E+'h10-s2-m3-registro.txt',out.join('\n')+'\n')};
(async()=>{ const {b,c,p}=await abrir(); await c.tracing.start({screenshots:true,snapshots:true});
 p.on('response',r=>{ if(r.url().includes(':8090')) log(`${r.request().method()} ${new URL(r.url()).pathname.replace(/[0-9a-f-]{36}/g,'{id}')} ${r.status()}`); });
 await entrar(p,'71000001',clave); log('ingreso: '+(await resumen(p)).slice(0,40));
 const rutas=['#/billetera/extracto','#/billetera/inicio'];
 for(let i=0;i<14;i++){ await p.mouse.move(100+i*7,300); await p.mouse.down(); await p.waitForTimeout(80); await p.mouse.up();
   await p.evaluate(r=>{location.hash=r},rutas[i%2]); await p.waitForTimeout(2500); const t=await resumen(p); log(`toque ${i+1}: ${/Hola de nuevo|Ya tengo cuenta/.test(t)?'EXPULSADO al ingreso':/Desbloque|Entrar con mi contraseña/.test(t)?'CANDADO':'dentro'} · ${t.slice(0,40)}`);
   await p.waitForTimeout(85000); }
 await p.screenshot({path:E+'h10-s2-m3-final.png'}); log('final: '+(await resumen(p)).slice(0,60)); await c.tracing.stop({path:E+'trace-h10-s2-m3.zip'}); await b.close(); })().catch(e=>log('ERR '+e.message.slice(0,200)));
