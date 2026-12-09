const {abrir,resumen,entrar}=require('./lib2'); const fs=require('fs');
const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
const clave=JSON.parse(fs.readFileSync('/tmp/ensayo-ejec4/operadores.json')).clave; const filas=[];
(async()=>{
 for (const [nombre,tel,cl] of [['1 credenciales correctas','71000001',clave],['2 contraseña mala','71000001','mala-clave-123'],['3 celular inexistente','79999999',clave],['4 correctas tras fallos','71000001',clave]]) {
  const {b,c,p,red,cons}=await abrir(); await c.tracing.start({screenshots:true,snapshots:true});
  await entrar(p,tel,cl); await p.screenshot({path:E+`h2-s1-m1-${nombre.replace(/ /g,'-')}.png`});
  filas.push(`| ingreso | ${nombre} | ${await resumen(p)} | ${red.filter(r=>r.includes('/sesion')).join(' ; ')} |`);
  await c.tracing.stop({path:E+`trace-h2-s1-m1-${nombre.replace(/ /g,'-')}.zip`}); await b.close(); }
 fs.writeFileSync(E+'h2-s1-m1-filas.md', filas.join('\n')+'\n'); console.log(filas.join('\n'));
})();
