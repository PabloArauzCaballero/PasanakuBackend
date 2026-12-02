// node cap.js nombre ruta esc_json [acciones_js]  — un solo navegador; ancho y tema se cambian en caliente
const L=require('./lib'),D=require('./doble');
const [nombre,ruta,escJ,acc]=process.argv.slice(2); const esc=JSON.parse(escJ||'{}');
const OUT='/home/user/PasanakuBackend/docs/trabajo/2026-12-01-revux1-movil/evidencia/';
const W=(esc.anchos||[360,390,768,1280]); const T=esc.temas||['claro','oscuro'];
const alto=w=> w===768?1024:(w===1280?800:800);
(async()=>{ const {b,p}=await L.open(390, 800, false, {storageState: esc.sinSesion?undefined:'state.json'});
 await D.instalar(p,esc);
 await p.goto('http://localhost:8090/'); await p.waitForTimeout(4500); await L.sem(p);
 if (esc.tut) { await p.getByRole('button',{name:'Dejar el tutorial'}).first().click({timeout:3000}).catch(()=>{}); }
 if (ruta && ruta!=='-') { await p.evaluate(r=>{location.hash=r}, ruta); }
 await p.waitForTimeout(esc.espera||3500);
 if (acc) await eval('(async()=>{'+acc+'})()');
 for (const t of T){ await p.emulateMedia({colorScheme: t==='oscuro'?'dark':'light'});
  for (const w of W){ await p.setViewportSize({width:w,height:alto(w)}); await p.waitForTimeout(w>=768?(esc.esperaAncho||5000):1200);
   const f=`${OUT}${nombre}-${w}-${t}.png`; await p.screenshot({path:f});
   if (esc.scroll && w===390) { for (let i=1;i<=esc.scroll;i++){ await p.mouse.move(195,400); await p.mouse.wheel(0,600); await p.waitForTimeout(800); await p.screenshot({path:`${OUT}${nombre}-${w}-${t}-s${i}.png`}); } await p.mouse.wheel(0,-600*esc.scroll*2); await p.waitForTimeout(600);} } }
 const bad=p._reqs.filter(x=>!/^2/.test(x) && !/version/.test(x)); console.log(nombre, 'consola-errores:',p._errs.filter(e=>!/404/.test(e)).length, 'no2xx:', bad.join(';')||'ninguno');
 await b.close(); })();
