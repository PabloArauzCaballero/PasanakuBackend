const { chromium } = require('playwright');
exports.abrir = async (opts={}) => {
  const b = await chromium.launch({args:['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream']}); const c = await b.newContext({ viewport: opts.vp||{ width: 390, height: 844 }, permissions:['camera'], colorScheme: opts.tema||'light', ...(opts.ctx||{}) });
  const p = await c.newPage(); const red=[]; const cons=[];
  p.on('console', m => { if (['error'].includes(m.type())) cons.push(m.text()); });
  p.on('response', r => { if (r.url().includes(':8090')) red.push(`${r.request().method()} ${new URL(r.url()).pathname} ${r.status()}`); });
  await p.goto('http://127.0.0.1:8091/'); await p.waitForTimeout(4000);
  await p.evaluate(()=>document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500);
  return { b, c, p, red, cons };
};
exports.texto = async p => p.evaluate(()=>[...document.querySelectorAll('flt-semantics')].map(e=>e.getAttribute('role')+'|'+(e.getAttribute('aria-label')||e.textContent||'').trim().slice(0,90)).filter(s=>s.split('|')[1]).join('\n'));
