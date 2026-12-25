const {abrir,texto,resumen}=require('./lib2'); const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
const tipo=async(p,i,v)=>{const tb=p.getByRole('textbox'); await tb.nth(i).click({force:true}); await p.waitForTimeout(500); await p.keyboard.type(v,{delay:50}); await p.waitForTimeout(300);};
const bots=async p=>(await texto(p)).split('\n').filter(l=>/^button/.test(l)).map(l=>l.split('|')[1]).join(' / ');
(async()=>{ const {b,c,p,red,cons}=await abrir(); await c.tracing.start({screenshots:true,snapshots:true});
 p.on('response',async r=>{ if(r.url().includes(':8090')&&r.request().method()!=='GET') console.log('  HTTP',r.request().method(),new URL(r.url()).pathname,r.status()); });
 await p.getByRole('button',{name:'Crear mi cuenta'}).click({force:true}); await p.waitForTimeout(2500);
 console.log('textboxes',await p.getByRole('textbox').count());
 await tipo(p,0,'70099110'); await tipo(p,1,'dec3alta10@pasanaku.test'); await tipo(p,2,'Clave-Sint-2026!'); await tipo(p,3,'Clave-Sint-2026!');
 await p.screenshot({path:E+'h10-s2-m2-fase1-llena.png'});
 await p.getByRole('button',{name:'Continuar'}).click({force:true}); await p.waitForTimeout(4000);
 console.log('TRAS CONTINUAR:',(await resumen(p)).slice(0,300)); console.log(' botones:',await bots(p)); await p.screenshot({path:E+'h10-s2-m2-codigo.png'});
 console.log('textboxes',await p.getByRole('textbox').count());
 await p.getByRole('textbox').first().click({force:true}); await p.waitForTimeout(1800); await p.keyboard.insertText('482915'); await p.waitForTimeout(500); await p.screenshot({path:E+'h10-s2-m2-codigo-escrito.png'});
 await p.getByRole('button',{name:'Continuar'}).click({force:true}); await p.waitForTimeout(4500);
 console.log('TRAS CODIGO:',(await resumen(p)).slice(0,400)); console.log(' botones:',await bots(p)); await p.screenshot({path:E+'h10-s2-m2-fase2.png'});


 for(const nombre of ['Frente','Dorso','De frente','Perfil izq.','Perfil der.']){
   await p.getByRole('button',{name:new RegExp('^'+nombre.replace('.','\\.')+', pendiente')}).click({force:true}).catch(()=>console.log('sin botón',nombre)); await p.waitForTimeout(1500);
   await p.getByRole('button',{name:'Tomar foto'}).click({force:true}).catch(()=>{}); await p.waitForTimeout(2500);
   console.log('['+nombre+'] tras tomar:', (await bots(p)).slice(0,160)); await p.screenshot({path:E+`h10-s2-m2-lamina-${nombre.replace(/[ .]/g,'-')}-a.png`});
   await p.getByRole('button',{name:'Abrir el escáner'}).click({force:true}).catch(()=>{}); await p.waitForTimeout(3000);
   await p.getByRole('button',{name:'Tomar foto'}).click({force:true}).catch(()=>{}); await p.waitForTimeout(5000);
   console.log('['+nombre+'] resultado:', (await resumen(p)).slice(0,200), '|', (await bots(p)).slice(0,200)); await p.screenshot({path:E+`h10-s2-m2-lamina-${nombre.replace(/[ .]/g,'-')}-b.png`}); }
 await c.tracing.stop({path:E+'trace-h10-s2-m2-fase1.zip'}); await b.close(); })();
