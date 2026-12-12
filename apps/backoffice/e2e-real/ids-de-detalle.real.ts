import { writeFileSync } from 'node:fs';
import { test } from '@playwright/test';
import { ingresar, ir, operador } from './apoyo';

/**
 * Arma la lista de rutas CON PARÁMETRO para `recorrido-3x2.real.ts`: toma el primer enlace de detalle que ofrece cada listado.
 * Los expedientes de identidad no se abren (traen fotos de personas, regla 90.2): se prueba un identificador inexistente.
 */
const NADIE = '00000000-0000-4000-8000-000000000000';
test('rutas de detalle que ofrecen los listados', async ({ page }) => {
  const rutas: string[] = [`/cumplimiento/verificaciones/${NADIE}`, `/operacion/recargas/${NADIE}`, '/tablero/catalogo-de-datos/aportes/pago', '/tablero/catalogo-de-datos/aportes/pago/ficha'];
  await ingresar(page, operador('OP_ADM'));
  for (const r of ['/operacion/recargas', '/operacion/grupos', '/cumplimiento/admisiones', '/operacion/admisiones', '/sistemas/operaciones', '/sistemas/catalogos-operativos', '/sistemas/roles-internos', '/sistemas/flujos', '/sistemas/proveedores', '/configuracion/reportes']) {
    await ir(page, r);
    await page.waitForTimeout(2500);
    const base = new URL(page.url()).pathname;
    const enlaces = await page.locator('main a[href], main tbody a[href]').evaluateAll((as) => as.map((a) => (a as HTMLAnchorElement).getAttribute('href') ?? ''));
    const detalle = enlaces.find((h) => h.startsWith(base + '/') && h.length > base.length + 1);
    console.log(r, '→', detalle ? detalle.replace(/[0-9a-f]{8}-[0-9a-f-]{27}/, '<uuid>') : 'sin enlace de detalle');
    if (detalle) rutas.push(detalle.split('?')[0]!);
  }
  writeFileSync(process.env['RUTAS_DETALLE'] ?? '/tmp/rutas-detalle.json', JSON.stringify([...new Set(rutas)]));
});
