// Arnes de recorrido para Flutter web (EJEC-3x). Locators por rol/nombre accesible sobre el arbol de
// semantica de Flutter; escritura tecla a tecla en el <input> de edicion que Flutter crea al enfocar.
const { chromium } = require('playwright');
const fs = require('fs');
const SENS = /(telefono|correo|nombre|apellido|documento|numero|titular|token|credencial|codigo|clave|contrasena|refresh|secreto|otp|valor)/i;
function enmascarar(o) {
  if (Array.isArray(o)) return o.map(enmascarar);
  if (o && typeof o === 'object') { const r = {}; for (const [k, v] of Object.entries(o)) r[k] = (SENS.test(k) && typeof v !== 'object') ? '***' : enmascarar(v); return r; }
  return o;
}
async function abrir({ ancho = 390, alto = 844, tema = 'light', log }) {
  const b = await chromium.launch({ args: ['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream', '--use-file-for-fake-video-capture=/tmp/claude-0/arnes/sec/camara.y4m'] });
  const ctx = await b.newContext({ viewport: { width: ancho, height: alto }, colorScheme: tema, locale: 'es-BO', timezoneId: 'America/La_Paz' });
  await ctx.grantPermissions(['camera']); const p = await ctx.newPage();
  const red = [], consola = [];
  p.on('console', m => { if (m.type() === 'error' || m.type() === 'warning' || process.env.TODA) consola.push(m.type()+': '+m.text().slice(0, 300)); }); p.on('pageerror', e => consola.push('pageerror: ' + String(e.message).slice(0,300) + ' STACK ' + String(e.stack).slice(0, 1500)));
  p.on('response', async r => {
    const u = r.url(); if (!u.includes('/api/v1/')) return;
    let cuerpo = ''; try { const t = await r.text(); try { cuerpo = JSON.stringify(enmascarar(JSON.parse(t))); } catch { cuerpo = t.slice(0, 0); } } catch {}
    const linea = `${r.request().method()} ${u.replace(/^.*\/api\/v1/, '/api/v1').replace(/([?&](telefono|correo)[^&]*)/g, '$1=***')} -> ${r.status()} ${cuerpo.slice(0, 600)}`;
    red.push(linea); if (log) fs.appendFileSync(log, linea + '\n');
  });
  return { b, ctx, p, red, consola };
}
async function semantica(p) {
  await p.waitForSelector('flt-glass-pane, flutter-view', { timeout: 30000 });
  const s = p.locator('flt-semantics-placeholder');
  for (let i = 0; i < 20 && !(await s.count()); i++) await p.waitForTimeout(250);
  if (await s.count()) await s.dispatchEvent('click');
}
async function escribir(p, nombre, texto) {
  const c = p.getByRole('textbox', { name: nombre }).first();
  for (let intento = 0; intento < 3; intento++) {
    await c.scrollIntoViewIfNeeded().catch(() => {});
    try { await c.click({ timeout: 3000 }); } catch { await c.focus(); }
    await p.waitForTimeout(300);
    await p.keyboard.press('Control+A'); await p.keyboard.press('Backspace');
    await p.waitForTimeout(150);
    await p.keyboard.type(texto, { delay: 60 });
    await p.waitForTimeout(300);
    const v = await c.inputValue().catch(() => null);
    if (v === null || v === texto) return;
    console.log(`ARNES: '${nombre}' quedo con ${v.length}/${texto.length} caracteres; reintento`);
  }
  throw new Error(`no pude escribir en ${nombre}`);
}
// Ingreso CU-04 por la UI real. Devuelve tras salir de la pantalla de ingreso.
async function ingresar(p, cel, clave) {
  await p.goto('http://localhost:4200/'); await semantica(p);
  await p.getByRole('button', { name: 'Ya tengo cuenta' }).click(); await p.waitForTimeout(1200);
  await escribir(p, 'Celular', cel);
  await escribir(p, 'Contraseña', clave);
  await p.getByRole('button', { name: 'Ingresar' }).click();
  for (let k = 0; k < 30; k++) { if (!(await p.getByRole('button', { name: 'Ingresar' }).count())) break; await p.waitForTimeout(1000); }
  await p.waitForTimeout(2500);
}
module.exports = { abrir, semantica, escribir, enmascarar, ingresar };
