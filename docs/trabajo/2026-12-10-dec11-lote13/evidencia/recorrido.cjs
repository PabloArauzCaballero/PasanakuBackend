// H7.S2.M3 · recorrido de la app Flutter (web) contra el stack local: solicitar recarga -> QA paga (pago de prueba) -> acreditada.
const { abrir, iniciar } = require('./base.cjs');
const CARPETA = process.env.CAPTURAS || '/tmp/l13shots';
const saldo = async (p) => (await p.locator('flt-semantics').allInnerTexts()).map(s => s.replace(/\s+/g, ' ')).find(t => /Bs\s?[\d.,]+/.test(t) && t.length < 40) || '?';
(async () => {
  const s = await abrir(CARPETA); const p = s.p; await iniciar(p);
  const tocar = async (txt, o = {}) => { const l = p.getByText(txt, { exact: o.exact ?? true })[o.ultimo ? 'last' : 'first'](); await l.waitFor({ timeout: 45000 }); await l.click({ force: true }); await p.waitForTimeout(1500); };
  await tocar('Ya tengo cuenta');
  const campos = p.getByRole('textbox');
  await campos.nth(0).click({ force: true }); await p.keyboard.type(process.env.TEL, { delay: 30 });
  await campos.nth(1).click({ force: true }); await p.keyboard.type(process.env.CLAVE, { delay: 30 });
  await tocar('Ingresar'); await p.getByText('Recargar', { exact: true }).first().waitFor({ timeout: 45000 }); await p.waitForTimeout(2500);
  if (await p.getByText('Dejar el tutorial').count()) await tocar('Dejar el tutorial');
  await s.foto('billetera-antes'); console.log('SALDO ANTES:', (await s.textos()).filter(t => /Bs/.test(t)).slice(0, 3));
  await tocar('Recargar'); await s.foto('recargar-monto');
  await tocar('Bs 50', { exact: false }); await tocar('Ver cuánto se acredita'); await p.getByText('Pagás').first().waitFor({ timeout: 45000 }); await s.foto('cotizacion');
  await tocar('Recargar', { ultimo: true }); await p.getByText('Simular pago').first().waitFor({ timeout: 45000 }); await s.foto('qr');
  await tocar('Simular pago');
  await p.getByText('Volver a mi billetera').first().waitFor({ timeout: 90000 }); await s.foto('acreditada');
  console.log('PANTALLA ACREDITADA:', (await s.textos()).slice(0, 12));
  await p.waitForTimeout(6000); /* la celebración de la acreditación no deja pulsar hasta que termina */ await tocar('Volver a mi billetera'); await p.waitForTimeout(3000);
  if (!(await p.getByText('Disponible').count())) { await p.getByText('Inicio', { exact: true }).first().click({ force: true }); await p.waitForTimeout(3000); } await s.foto('billetera-despues');
  console.log('SALDO DESPUES:', (await s.textos()).filter(t => /Bs/.test(t)).slice(0, 3));
  for (const [w, h, n] of [[768, 1024, 'tablet'], [1280, 800, 'escritorio']]) { await p.setViewportSize({ width: w, height: h }); await p.waitForTimeout(2000); await s.foto('billetera-' + n); }
  console.log('RED:\n' + s.red.join('\n')); console.log('CONSOLA:', JSON.stringify(s.consola));
  await s.b.close();
})().catch(e => { console.error('FALLO', e.message.split('\n')[0]); process.exit(1); });
