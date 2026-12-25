const {abrir,texto,entrar,resumen}=require('./lib2'); const fs=require('fs');
const E='/home/user/PasanakuBackend/docs/trabajo/2026-12-09-dec3-alta-atlas/evidencia/';
const clave=JSON.parse(fs.readFileSync('/tmp/ensayo-ejec4/operadores.json')).clave; const out=[];
(async()=>{ for(const [vn,vp] of [['movil',{width:360,height:740}],['tablet',{width:768,height:1024}],['escritorio',{width:1280,height:800}]]) for(const tema of ['light','dark']){
  const {b,c,p,cons}=await abrir({vp,tema}); await c.tracing.start({screenshots:true,snapshots:true}); await entrar(p,'71000003',clave); await p.waitForTimeout(1500);
  const guia=/Dejar el tutorial|Paso 1 de 3/.test(await texto(p)); await p.screenshot({path:E+`h1-s1-m4-guia-${vn}-${tema}.png`});
  await p.getByRole('button',{name:'Dejar el tutorial'}).click({force:true}).catch(()=>{}); await p.waitForTimeout(800);
  await p.goto('http://127.0.0.1:8091/#/identidad/perfil'); await p.waitForTimeout(5000); await p.evaluate(()=>document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500);
  await p.getByRole('button',{name:'Dejar el tutorial'}).click({force:true}).catch(()=>{}); await p.waitForTimeout(800);
  for(let i=0;i<5 && !(await p.getByRole('button',{name:/Ver la guía otra vez/i}).count());i++){ await p.mouse.move(vp.width/2,vp.height/2); await p.mouse.wheel(0,400); await p.waitForTimeout(600);} 
  const boton=await p.getByRole('button',{name:/Ver la guía otra vez/i}).count(); await p.screenshot({path:E+`h1-s1-m4-perfil-${vn}-${tema}.png`});
  out.push(`| ${vn} ${vp.width}x${vp.height} | ${tema} | guía superpuesta al entrar: ${guia} | botón «Ver la guía otra vez» en Perfil: ${boton>0} | errores de consola: ${cons.length} |`); console.log(out[out.length-1]);
  await c.tracing.stop({path:E+`trace-h1-s1-m4-${vn}-${tema}.zip`}); await b.close(); }
 fs.writeFileSync(E+'h1-s1-m4.md',out.join('\n')+'\n'); })();
