const L=require('./lib');
async function escribir(p, loc, txt){ const bb=await loc.boundingBox(); await p.mouse.click(bb.x+bb.width/2, bb.y+bb.height/2); await p.waitForTimeout(400); await p.keyboard.type(txt,{delay:80}); await p.waitForTimeout(300); }
exports.escribir=escribir;
if (require.main===module) (async()=>{ const {b,ctx,p}=await L.open(390,844);
 await p.goto('http://localhost:8090/'); await p.waitForTimeout(6000); await L.sem(p);
 await p.getByRole('button',{name:'Ya tengo cuenta'}).last().click(); await p.waitForTimeout(3000); await L.sem(p);
 const ins=p.locator('input');
 await escribir(p, ins.nth(0), process.env.CELULAR_SIMULADO||'(celular del simulado)');
 await p.mouse.click(190,451); await p.waitForTimeout(400); await p.keyboard.type(process.env.CLAVE_SIMULADO||'(clave del simulado)',{delay:80}); await p.waitForTimeout(500);
 await p.screenshot({path:'/tmp/claude-0/rev3/x1.png'});
 await p.getByRole('button',{name:'Ingresar'}).last().click(); await p.waitForTimeout(6000);
 await p.mouse.click(40,189); await p.waitForTimeout(400); await p.keyboard.type('123456',{delay:120}); await p.waitForTimeout(800); await p.getByRole('button',{name:'Confirmar'}).last().click({timeout:5000}).catch(e=>console.log('noconf')); await p.waitForTimeout(6000); await p.screenshot({path:'/tmp/claude-0/rev3/x2.png'});
 console.log(p._reqs.join('\n')); console.log('errs',p._errs.join('\n'));
 await ctx.storageState({path:'/tmp/claude-0/rev3/arnes/state.json'});
 await b.close(); })();
