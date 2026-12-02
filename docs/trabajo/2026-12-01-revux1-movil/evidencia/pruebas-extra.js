const L=require('./lib'),D=require('./doble');
const OUT='/home/user/PasanakuBackend/docs/trabajo/2026-12-01-revux1-movil/evidencia/';
const G=D.ids.G,P=D.ids.P,U=D.ids.U;
(async()=>{
 // 1) Texto al 200 %: Flutter web toma la escala del font-size raíz del documento
 { const {b,ctx,p}=await L.open(390,844,false,{storageState:'state.json'});
   await ctx.addInitScript(()=>{document.addEventListener('DOMContentLoaded',()=>{document.documentElement.style.fontSize='32px';});});
   await D.instalar(p,{detalle:'curso'});
   await p.goto('http://localhost:8090/'); await p.waitForTimeout(5000);
   console.log('escala html', await p.evaluate(()=>getComputedStyle(document.documentElement).fontSize));
   await p.screenshot({path:OUT+'texto200-billetera-390-claro.png'});
   for (const [n,r] of [['texto200-grupo-curso',`/pasanaku/grupos/${G}?participante=${P}&usuario=${U}&nombre=Pasanaku%20de%20la%20oficina`],['texto200-mi-aporte',`/pasanaku/mi-estado?participante=${P}&usuario=${U}&grupo=${G}&nombre=Pasanaku%20de%20la%20oficina`],['texto200-crear-grupo','/pasanaku/grupos/nuevo'],['texto200-recargar','/billetera/recargar']]){
     await p.evaluate(r=>{location.hash=r},r); await p.waitForTimeout(3000); await p.screenshot({path:OUT+n+'-390-claro.png'}); }
   await b.close(); }
 // 2) Crear grupo: validación y envío
 { const {b,p}=await L.open(390,844,false,{storageState:'state.json'});
   await D.instalar(p,{}); let posts=0;
   p.on('request',r=>{ if(r.method()==='POST' && /\/grupos$/.test(r.url())) posts++; });
   await p.route('**/api/v1/grupos', async r=>{ if(r.request().method()!=='POST') return r.continue(); await new Promise(s=>setTimeout(s,2500)); r.fulfill({status:422,contentType:'application/problem+json',body:JSON.stringify({type:'about:blank',title:'Regla de negocio',status:422,code:'MONTO_FUERA_DE_RANGO',detail:'El monto supera el máximo permitido para tu etapa.'})}); });
   await p.goto('http://localhost:8090/'); await p.waitForTimeout(4500); await L.sem(p);
   await p.evaluate(()=>{location.hash='/pasanaku/grupos/nuevo'}); await p.waitForTimeout(3000);
   const ins=p.locator('flt-semantics input');
   await ins.nth(1).click(); await p.keyboard.type('Ab'); await ins.nth(3).click(); await p.keyboard.type('0'); await p.keyboard.press('Tab'); await p.waitForTimeout(800);
   await p.screenshot({path:OUT+'crear-grupo-invalido-390-claro.png'});
   await ins.nth(1).click(); await p.keyboard.type('c oficina'); await ins.nth(3).click(); await p.keyboard.press('Backspace'); await p.keyboard.type('99999'); await p.waitForTimeout(600);
   const btn=p.getByRole('button',{name:'Crear grupo'}).first();
   await btn.click(); await btn.click({timeout:1500}).catch(()=>{}); await p.waitForTimeout(500);
   await p.screenshot({path:OUT+'crear-grupo-enviando-390-claro.png'});
   await p.waitForTimeout(3500); await p.screenshot({path:OUT+'crear-grupo-rechazo-422-390-claro.png'});
   await p.mouse.move(195,400); await p.mouse.wheel(0,1500); await p.waitForTimeout(800); await p.screenshot({path:OUT+'crear-grupo-rechazo-422-390-claro-s1.png'});
   console.log('POST /grupos enviados:',posts);
   console.log((await L.tree(p)).split('\n').filter(l=>/INPUT|alert|Monto|monto|supera/.test(l)).join('\n'));
   await b.close(); }
 // 3) Teclado: Tab por la billetera, captura de foco
 { const {b,p}=await L.open(390,844,false,{storageState:'state.json'});
   await D.instalar(p,{}); await p.goto('http://localhost:8090/'); await p.waitForTimeout(5000);
   for (let i=0;i<4;i++){ await p.keyboard.press('Tab'); await p.waitForTimeout(300);} await p.screenshot({path:OUT+'teclado-foco-billetera-390-claro.png'});
   await p.evaluate(()=>{location.hash='/pasanaku/grupos/nuevo'}); await p.waitForTimeout(3000);
   for (let i=0;i<3;i++){ await p.keyboard.press('Tab'); await p.waitForTimeout(300);} await p.screenshot({path:OUT+'teclado-foco-crear-grupo-390-claro.png'});
   await b.close(); }
})();
