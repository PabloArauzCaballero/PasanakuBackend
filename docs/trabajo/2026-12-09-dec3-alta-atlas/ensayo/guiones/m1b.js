const {chromium}=require('playwright'); const {texto}=require('./lib'); const fs=require('fs');
const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
(async()=>{ const out=[]; const b=await chromium.launch();
 for (const ruta of ['/#/billetera/inicio','/#/billetera/retirar','/#/identidad/perfil','/#/pasanaku']) {
  const c=await b.newContext({viewport:{width:390,height:844}}); await c.tracing.start({screenshots:true,snapshots:true}); const p=await c.newPage();
  const cons=[]; p.on('console',m=>{if(m.type()==='error')cons.push(m.text())});
  await p.goto('http://127.0.0.1:8091'+ruta); await p.waitForTimeout(5000);
  await p.evaluate(()=>document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500);
  const t=(await texto(p)); const login=/Hola de nuevo|Ya tengo cuenta|Crear mi cuenta/.test(t); const interna=/Tu billetera|Ocultar saldo/.test(t);
  await p.screenshot({path:E+`h10-s2-m1-${ruta.replace(/[^a-z]/g,'-')}.png`});
  out.push(`| ${ruta} | url final ${p.url().replace('http://127.0.0.1:8091','')} | login/portada=${login} | pantalla interna=${interna} |`);
  await c.tracing.stop({path:E+`trace-h10-s2-m1-${ruta.replace(/[^a-z]/g,'-')}.zip`}); await c.close(); }
 fs.writeFileSync(E+'h10-s2-m1.md', out.join('\n')+'\n'); console.log(out.join('\n')); await b.close(); })();
