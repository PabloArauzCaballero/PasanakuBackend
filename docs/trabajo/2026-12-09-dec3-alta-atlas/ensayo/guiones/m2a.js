const {abrir,texto,resumen}=require('./lib2'); const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
(async()=>{ const {b,c,p,red,cons}=await abrir(); await c.tracing.start({screenshots:true,snapshots:true});
 await p.getByRole('button',{name:'Crear mi cuenta'}).click({force:true}); await p.waitForTimeout(2500);
 for(let i=0;i<6;i++){ const t=await texto(p); console.log('PANT',i,(await resumen(p)).slice(0,160)); console.log('  botones:',t.split('\n').filter(l=>/^button/.test(l)).map(l=>l.split('|')[1]).join(' / ')); await p.screenshot({path:E+`h10-s2-m2-pantalla-${i}.png`});
   const sig=p.getByRole('button',{name:/^(Siguiente|Continuar|Empezar|Entendido|Seguir)/}).first(); if(!(await sig.count())) break; await sig.click({force:true}); await p.waitForTimeout(1800); }
 await c.tracing.stop({path:E+'trace-h10-s2-m2-tour.zip'}); await b.close(); })();
