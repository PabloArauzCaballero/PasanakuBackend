import { mkdirSync } from 'node:fs';
import { expect, test } from '@playwright/test';
import { capturar3x2, ingresar, ir, operador, vigilar } from './apoyo';

/**
 * Prueba visual de dec4 contra el stack LOCAL REAL (sesión real con TOTP, sin `page.route`): pantallas del backoffice que
 * tocan los planes de backoffice (tablero, admisiones, mensajería con sus vacíos que explican, bitácora, ayuda) en
 * 390/768/1440 × claro/oscuro. Las capturas se MIRAN a mano (regla 95.7.2); este spec solo exige consola y red sin errores.
 * `CAPTURAS_DIR` fija la carpeta (nota F8 del plan 2026-10-24: sin ella un e2e reescribe evidencia de otros carriles).
 */
const CAPTURAS = process.env['CAPTURAS_DIR'] ?? '../../docs/trabajo/2026-12-09-dec4-backoffice/evidencia/visual';
const RUTAS: Array<[string, string]> = [
  ['/tablero', 'tablero'],
  ['/admisiones', 'admisiones'],
  ['/configuracion/mensajeria', 'mensajeria'],
  ['/sistemas/bitacora', 'bitacora'],
  ['/ayuda', 'ayuda'],
];

test('pantallas del backoffice en 3 anchos y 2 temas, sin errores de consola ni de red', async ({ page }) => {
  test.setTimeout(10 * 60_000);
  mkdirSync(CAPTURAS, { recursive: true });
  await ingresar(page, operador('OP_ADM'));
  // Después del ingreso: el 422 AP-CU04-03 (segundo factor) y el 401 de refrescar sin cookie son el apretón de manos del login.
  const vigia = vigilar(page);
  for (const [ruta, nombre] of RUTAS) {
    await ir(page, ruta);
    await page.waitForLoadState('networkidle', { timeout: 20_000 }).catch(() => undefined);
    await expect(page.locator('h1').first()).toBeVisible();
    await capturar3x2(page, CAPTURAS, nombre);
  }
  // ENVIRONMENT declarado: `notificaciones` no está en el stack local de 8 servicios, así que el proxy responde 502 y la
  // pantalla de mensajería muestra su estado de error (también capturado). Nada más puede fallar.
  const esperadas = (t: string) => /^502 GET \/api\/v1\/notificaciones\//.test(t);
  expect(vigia.malas.filter((m) => !esperadas(m)), 'respuestas ≥ 400 inesperadas').toEqual([]);
  expect(
    vigia.errores.filter((e) => !/Failed to load resource.*502|notificaciones/i.test(e)),
    'errores de consola inesperados',
  ).toEqual([]);
  console.log('ENVIRONMENT esperado:', JSON.stringify(vigia.malas));
});
