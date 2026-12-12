const { chromium } = require('playwright');
(async()=>{
 const b=await chromium.launch({proxy:{server:'http://127.0.0.1:9',bypass:'*'},args:['--no-proxy-server','--host-resolver-rules=MAP api.aportaya.test 127.0.0.1']});
 const c=await b.newContext({ignoreHTTPSErrors:true,viewport:{width:390,height:844}}); const p=await c.newPage();
 p.on('console',m=>{ if(m.type()==='error') console.log('CONSOLA',m.text().slice(0,200)); });
 p.on('response',r=>{ if(r.url().includes('/api/')) console.log(r.status(), r.request().method(), r.url().replace('https://api.aportaya.test:4300','')); });
 await p.goto('https://api.aportaya.test:4300/#/ingreso'); await p.waitForTimeout(6000);
 await p.evaluate(()=>document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500);
 await p.screenshot({path:'/tmp/ex1.png'});
 console.log((await p.locator('flt-semantics').allInnerTexts()).slice(0,30).map(s=>s.slice(0,80)));
 await b.close();})();
