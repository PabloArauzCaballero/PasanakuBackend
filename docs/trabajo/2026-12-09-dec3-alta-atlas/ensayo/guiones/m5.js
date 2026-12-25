const {abrir,texto,entrar,resumen}=require('./lib2'); const fs=require('fs');
const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
const clave=JSON.parse(fs.readFileSync('/tmp/ensayo-ejec4/operadores.json')).clave; const out=[]; const log=s=>{out.push(s);console.log(s)};
(async()=>{ const {b,c,p,red,cons}=await abrir(); await c.tracing.start({screenshots:true,snapshots:true}); await entrar(p,'71000001',clave);
 const r1=await resumen(p); log('| cuenta A billetera | '+r1.slice(0,260)+' |');
 await p.goto('http://127.0.0.1:8091/#/identidad/perfil'); await p.waitForTimeout(5000); await p.evaluate(()=>document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500);await p.waitForTimeout(3000); await p.screenshot({path:E+'h10-s2-m5-perfil-guia.png'}); await p.getByRole('button',{name:'Dejar el tutorial'}).click({force:true}); await p.waitForTimeout(1500); for(let i=0;i<6 && !(await p.getByRole('button',{name:/Cerrar sesión/i}).count());i++){ await p.mouse.move(195,500); await p.mouse.wheel(0,500); await p.waitForTimeout(800);} await p.screenshot({path:E+'h10-s2-m5-perfil.png'});
 log('| perfil botones | '+(await texto(p)).split('\n').filter(l=>/^button/.test(l)).map(l=>l.split('|')[1]).join(' / ')+' |');
 const cs=p.getByRole('button',{name:/Cerrar sesión/i}); await cs.first().click({force:true}); const t0=Date.now();
 const conf=p.getByRole('button',{name:/Cerrar sesión|Sí|Confirmar|Salir/i}); await p.waitForTimeout(800);
 let t=await texto(p); if(!/Ya tengo cuenta|Hola de nuevo/.test(t)){ log('| confirmación | '+(await resumen(p)).slice(0,160)+' |'); await p.screenshot({path:E+'h10-s2-m5-confirmar.png'}); const b2=p.getByRole('button',{name:/Cerrar sesión|Sí|Confirmar|Salir/i}).last(); await b2.click(); }
 await p.getByRole('button',{name:/Ya tengo cuenta|Ingresar/}).first().waitFor({timeout:8000}); log(`| tiempo hasta ingreso | ${((Date.now()-t0)/1000).toFixed(1)} s |`);
 await p.screenshot({path:E+'h10-s2-m5-ingreso.png'});
 const stor=await p.evaluate(()=>Object.keys(localStorage).concat(['IDB:'+(typeof indexedDB)]).join(','));
 log('| almacenamiento tras salir (claves) | '+stor.slice(0,200)+' |');
 await p.reload(); await p.waitForTimeout(5000); await p.evaluate(()=>document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500); log('| recargar tras cerrar sesión | '+(await resumen(p)).slice(0,120)+' |');
 if(await p.getByRole('button',{name:'Ya tengo cuenta'}).count()) { await entrar(p,'71000002',clave); } else { const tb=p.getByRole('textbox'); await tb.nth(0).click(); await p.keyboard.type('71000002'); await tb.nth(1).click(); await p.keyboard.type(clave); await p.getByRole('button',{name:'Ingresar'}).click(); await p.waitForTimeout(4000); }
 const r2=await resumen(p); log('| cuenta B billetera | '+r2.slice(0,260)+' |'); await p.screenshot({path:E+'h10-s2-m5-cuenta-b.png'});
 log('| /sesiones y cierre | '+red.filter(r=>/sesion/.test(r)).join(' ; ')+' |'); log('| HTTP >=400 | '+[...new Set(red.filter(r=>/ (4|5)\d\d$/.test(r)))].join(' ; ')+' |'); log('| consola errores | '+cons.length+': '+cons.join(' || ').slice(0,200)+' |');
 await c.tracing.stop({path:E+'trace-h10-s2-m5.zip'}); fs.writeFileSync(E+'h10-s2-m5.md',out.join('\n')+'\n'); await b.close(); })().catch(e=>{console.log('ERR',e.message.slice(0,300));process.exit(1)});
