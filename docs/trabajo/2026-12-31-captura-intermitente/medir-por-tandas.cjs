const {chromium}=require('@playwright/test');
const esperar=process.argv[2]==='si', seg=+process.argv[3]||25;
(async()=>{const b=await chromium.launch({args:process.argv.slice(4)});let n=0,mal=0;const msgs={};const fin=Date.now()+seg*1000;
 while(Date.now()<fin){const c=await b.newContext({viewport:{width:1280,height:900}});const p=await c.newPage();
  await p.setContent('<style>body{margin:0}div{height:400px;background:linear-gradient(red,blue);box-shadow:0 0 90px #000;filter:blur(1px)}</style>'+'<div>x</div>'.repeat(12));
  await p.setViewportSize({width:360,height:740}); await p.evaluate(()=>document.documentElement.setAttribute('data-theme','dark'));
  if(esperar) await p.evaluate(()=>new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r))));
  n++; try{await p.screenshot({fullPage:true})}catch(e){mal++;const m=e.message.split('\n')[0];msgs[m]=(msgs[m]||0)+1}
  await c.close()}
 console.log(esperar?'con espera':'sin espera',b.version(),n,'capturas',mal,'fallas',JSON.stringify(msgs));await b.close()})()
