// Paso 5 por la UI real: cada integrante abre su grupo, toca «Aportar Bs … · vence …» y paga la cuota con su saldo (CU-21).
// QUIEN=<celular>. Guarda el pedido EXACTO que mando la app (url, Idempotency-Key, cuerpo) para repetirlo por API (duplicado).
// Sin dobles en este archivo (el saldo viene de la recarga del paso5.py pre).
const { abrir, ingresar } = require('./arnes');
const fs = require('fs'); const sec = JSON.parse(fs.readFileSync('sec/persona.json'));
const CAP = process.env.CAP, QUIEN = process.env.QUIEN || sec.cel, n = QUIEN.slice(-2);
const snap = async (p, s) => { await p.waitForTimeout(800); await p.screenshot({ path: `${CAP}/h1x-paso5-${s}-${n}-390-light.png` }); };
const dump = async (p) => console.log(await p.locator('body').ariaSnapshot());
(async () => {
  const { b, p, consola } = await abrir({ log: process.env.LOG });
  const clic = async (s) => { const l = p.getByRole('button', { name: s, exact: !(s instanceof RegExp) }); if (await l.count() && await l.last().isEnabled()) { await l.last().click(); await p.waitForTimeout(1500); return true; } return false; };
  let envios = 0;
  p.on('request', r => { if (/\/aportes\/obligaciones\/[^/]+\/(pagos|pago-con-saldo)$/.test(r.url()) && r.method() === 'POST') envios++; });
  p.on('response', async r => {
    if (!/\/aportes\/obligaciones\/[^/]+\/(pagos|pago-con-saldo)$/.test(r.url()) || r.request().method() !== 'POST') return;
    const h = r.request().headers();
    let resp = null; try { resp = await r.json(); } catch {}
    fs.appendFileSync('sec/paso5-pedidos.jsonl', JSON.stringify({ cel: QUIEN, url: r.url(), clave: h['idempotency-key'], cuerpo: JSON.parse(r.request().postData() || '{}'), estado: r.status(), respuesta: resp }) + '\n');
    console.log('PAGO', r.status(), 'Idempotency-Key presente:', !!h['idempotency-key']);
  });
  try {
    await ingresar(p, QUIEN, sec.clave); await clic('Dejar el tutorial');
    await clic('Grupos'); await p.waitForTimeout(1500); await clic(new RegExp('Grupo ' + sec.grupo)); await p.waitForTimeout(3000);
    await snap(p, '01-grupo');
    console.log('ABRE APORTAR:', await clic(/^Aportar Bs/)); await p.waitForTimeout(2500);
    await snap(p, '02-aportar'); await dump(p);
    // Doble toque a propósito: el botón tiene que bloquearse (95.3.4) y salir UN solo POST.
    const boton = p.getByRole('button', { name: /^Aportar/ }).last();
    await boton.click(); await boton.click({ timeout: 1500 }).catch(() => console.log('segundo toque: botón ya no disponible'));
    for (let k = 0; k < 30; k++) { if (envios && !(await p.getByRole('button', { name: /^Aportar/ }).count())) break; await p.waitForTimeout(1000); }
    await p.waitForTimeout(2500);
    console.log('POST /pagos enviados por la app:', envios);
    await snap(p, '03-resultado'); await dump(p);
    await clic(/^(Listo|Volver|Ver mi grupo|Entendido)/); await p.waitForTimeout(2000);
    await p.goBack().catch(() => {}); await p.waitForTimeout(2500);
    await snap(p, '04-despues');
  } finally { console.log('CONSOLA', JSON.stringify(consola.filter(c => !/GL Driver/.test(c)))); await b.close(); }
})();
