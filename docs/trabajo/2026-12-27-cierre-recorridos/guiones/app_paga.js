// La app web (flutter build web --profile, API=http://localhost:4400/api/v1) servida por espejo.py: ingresa y paga su cuota.
//   APP_TEL=<celular sintetico sin +591> APP_CLAVE=<clave de desarrollo> node app_paga.js <carpeta de capturas>
const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 390, height: 844 }, locale: 'es-BO' });
  const fallas = []; p.on('console', m => m.type() === 'error' && fallas.push(m.text().slice(0, 160)));
  p.on('response', r => r.url().includes('/api/') && r.status() >= 400 && fallas.push(r.status() + ' ' + new URL(r.url()).pathname));
  const ver = async n => { await p.waitForTimeout(3000); console.log('--- ' + n); console.log(await p.locator('body').ariaSnapshot()); await p.screenshot({ path: `${process.argv[2]}/${n}.png` }); };
  const tocar = async (nombre) => { await p.getByRole('button', { name: nombre, exact: true }).click(); await p.waitForTimeout(2000); };
  const escribir = async (nombre, texto) => { await p.getByRole('textbox', { name: nombre }).click(); await p.waitForTimeout(800); await p.keyboard.type(texto, { delay: 60 }); };
  await p.goto('http://localhost:4400/', { waitUntil: 'networkidle', timeout: 60000 });
  await p.locator('flt-semantics-placeholder').evaluate(e => e.click());
  await tocar('Ya tengo cuenta'); await escribir('Celular', process.env.APP_TEL); await escribir('Contraseña', process.env.APP_CLAVE);
  await tocar('Ingresar'); await ver('billetera'); await tocar('Dejar el tutorial').catch(() => {});
  await tocar('Aportar'); await ver('antes-de-pagar'); await tocar('Aportar Bs 100,00'); await ver('despues-de-pagar');
  await tocar('Inicio'); await ver('inicio');
  console.log('errores de consola o de API:', fallas); await b.close();
})();
