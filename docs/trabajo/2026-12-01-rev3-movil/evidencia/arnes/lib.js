const { chromium } = require('playwright');
exports.open = async (w=390,h=844,opts={}) => {
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport:{width:w,height:h}, deviceScaleFactor:1, ...opts });
  const p = await ctx.newPage();
  p._errs=[]; p._reqs=[];
  p.on('console', m=>{ if(m.type()==='error') p._errs.push(m.text()); });
  p.on('pageerror', e=>p._errs.push('PAGEERROR '+e.message));
  p.on('response', r=>{ if(r.url().includes('/api/v1/')) p._reqs.push(`${r.status()} ${r.request().method()} ${r.url().replace(/^.*\/api\/v1/,'')}`); });
  return {b,ctx,p};
};
exports.sem = async (p) => { await p.evaluate(()=>{const e=document.querySelector('flt-semantics-placeholder'); if(e) e.click();}).catch(()=>{}); await p.waitForTimeout(600); };
exports.tree = async (p) => p.evaluate(()=>{const out=[];document.querySelectorAll('flt-semantics, flt-semantics input, flt-semantics [role]').forEach(n=>{const r=n.getAttribute('role');const l=n.getAttribute('aria-label');const t=(n.childNodes.length&&n.childNodes[0].nodeType===3)?n.childNodes[0].textContent:'';const d=n.getAttribute('aria-disabled');const rect=n.getBoundingClientRect(); if(r||l||t) out.push(`${n.tagName.toLowerCase()} role=${r||''} name="${l||t||''}"${d?' disabled':''} ${Math.round(rect.width)}x${Math.round(rect.height)}`);});return out.join('\n');});
