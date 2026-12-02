const L=require('./lib'),D=require('./doble');
const G=D.ids.G,P=D.ids.P,U=D.ids.U;
(async()=>{ const {chromium}=require('playwright'); const b=await chromium.launch();
 for (const [n,r] of [['oscuro-directo-cobrar',`/pasanaku/grupos/${G}/cobrar?nombre=Pasanaku%20de%20la%20oficina`],['oscuro-directo-detalle',`/pasanaku/grupos/${G}?participante=${P}&usuario=${U}`],['oscuro-directo-aportar',`/pasanaku/obligaciones/${D.ids.OB}/aportar`]]) {
  const ctx=await b.newContext({viewport:{width:390,height:844},colorScheme:'dark',storageState:'/tmp/claude-0/rev3/arnes/state.json'});
  const p=await ctx.newPage(); await D.instalar(p,{cobro:'datos',cuota:'datos',detalle:'curso'});
  await p.goto('http://localhost:8090/'); await p.waitForTimeout(5500); await L.sem(p);
  await p.getByRole('button',{name:'Dejar el tutorial'}).last().click({timeout:2500}).catch(()=>{});
  await p.evaluate(r=>{location.hash=r}, r); await p.waitForTimeout(4000);
  await p.screenshot({path:`/tmp/claude-0/rev3/capturas/${n}-390-dark.png`});
  await p.getByRole('button',{name:/Cobrar mi turno/}).last().click({timeout:2000}).then(async()=>{ await p.waitForTimeout(3500); await p.screenshot({path:`/tmp/claude-0/rev3/capturas/${n}-push-cobrar-390-dark.png`}); }).catch(()=>{});
  await ctx.close(); }
 await b.close(); })();
