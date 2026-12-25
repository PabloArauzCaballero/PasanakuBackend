// Ayudas del recorrido de la app web contra el stack local. Credenciales: solo por entorno, nunca impresas.
const { chromium } = require('playwright');
const fs = require('fs');
exports.abrir = async (carpeta) => {
  fs.mkdirSync(carpeta, { recursive: true });
  const b = await chromium.launch({ proxy: { server: 'http://127.0.0.1:9', bypass: '*' }, args: ['--host-resolver-rules=MAP api.aportaya.test 127.0.0.1'] });
  const c = await b.newContext({ ignoreHTTPSErrors: true, viewport: { width: 390, height: 844 }, deviceScaleFactor: 1 });
  const p = await c.newPage();
  const red = []; const consola = [];
  p.on('console', m => { if (m.type() === 'error') consola.push(m.text().slice(0, 300)); });
  p.on('response', r => { if (r.url().includes('/api/')) { red.push(`${r.status()} ${r.request().method()} ${r.url().replace('https://api.aportaya.test:4300/api/v1', '')}`); } });
  let n = 0;
  const foto = async (nombre) => { await p.waitForTimeout(600); await p.screenshot({ path: `${carpeta}/${String(++n).padStart(2, '0')}-${nombre}.png` }); };
  const textos = async () => (await p.locator('flt-semantics').allInnerTexts()).map(s => s.replace(/\s+/g, ' ').slice(0, 90)).filter((v, i, a) => v && a.indexOf(v) === i);
  return { b, p, red, consola, foto, textos };
};
exports.iniciar = async (p) => {
  await p.goto('https://api.aportaya.test:4300/#/ingreso'); await p.waitForTimeout(6000);
  await p.evaluate(() => document.querySelector('flt-semantics-placeholder')?.click()); await p.waitForTimeout(1500);
};
