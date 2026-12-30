// Conductor de la app web contra la pila real (ver ../../../2026-12-27-cierre-recorridos/guiones/espejo.py).
//   NODE_PATH=<repo>/node_modules node pantallas.cjs <pasos.json> <carpeta de capturas>
// Pasos: [["ir","#/g/x"],["tocar","Nombre"],["escribir","Campo","texto"],["ver","nombre"],["atras"],["caja",indice,"texto"],["esperar",ms]]
const { chromium } = require('playwright');
const pasos = JSON.parse(require('fs').readFileSync(process.argv[2]));
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 390, height: 844 }, locale: 'es-BO', colorScheme: process.env.TEMA || 'light' });
  const fallas = [];
  p.on('console', (m) => m.type() === 'error' && fallas.push(m.text().slice(0, 120)));
  p.on('response', (r) => r.url().includes('/api/') && r.status() >= 400 && fallas.push(r.status() + ' ' + new URL(r.url()).pathname.replace(/[0-9a-f-]{36}/g, '{id}')));
  const abrir = async (ruta) => {
    await p.goto(`http://localhost:4400/${ruta}`, { waitUntil: 'networkidle', timeout: 60000 });
    await p.locator('flt-semantics-placeholder').evaluate((e) => e.click()).catch(() => {});
    await p.waitForTimeout(2000);
  };
  await abrir('');
  for (const [que, a, texto] of pasos) {
    try {
      if (que === 'ir') { await p.evaluate((h) => { location.hash = h; }, a); await p.waitForTimeout(3000); }
      if (que === 'tocar') { await p.getByRole('button', { name: a }).first().click({ timeout: 15000 }); await p.waitForTimeout(2500); }
      if (que === 'escribir') { await p.getByRole('textbox', { name: a }).first().click({ timeout: 15000 }); await p.waitForTimeout(600); await p.keyboard.press('Control+a'); await p.keyboard.type(texto, { delay: 30 }); }
      if (que === 'caja') { await p.getByRole('textbox').nth(a).click({ timeout: 15000 }); await p.waitForTimeout(600); await p.keyboard.press('Control+a'); await p.keyboard.type(texto, { delay: 60 }); await p.waitForTimeout(800); }
      if (que === 'teclear') { await p.keyboard.type(a, { delay: 60 }); await p.waitForTimeout(1500); }
      if (que === 'esperar') await p.waitForTimeout(a);
      if (que === 'ver') {
        await p.waitForTimeout(2500);
        console.log(`--- ${a}`);
        console.log(await p.locator('body').ariaSnapshot());
        await p.screenshot({ path: `${process.argv[3]}/${a}.png` });
      }
    } catch (e) {
      console.log(`PASO FALLIDO ${que} ${a}: ${String(e).split('\n')[0]}`);
      console.log(await p.locator('body').ariaSnapshot());
      break;
    }
  }
  console.log('errores de consola o de API:', JSON.stringify([...new Set(fallas)]));
  await b.close();
})();
