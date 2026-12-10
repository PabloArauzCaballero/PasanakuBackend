import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { test } from '@playwright/test';
import { ingresar, ir, operador, VISTAS } from './apoyo';

/**
 * H2.S2.M2 (recorrido-real-local) · cada ruta estática del backoffice contra el stack LOCAL REAL, en 3 viewports × claro/oscuro.
 * Por combinación registra: URL final, h1, desborde horizontal, respuestas ≥ 400 y errores de consola, y deja la captura en
 * `CAPTURAS_DIR` (fuera del repo: la regla 40 no deja versionar imágenes). Entradas: `RUTAS_ARCHIVO` (JSON de rutas),
 * `MATRIZ_SALIDA`, `OP_PREFIJO`. No decide: genera la matriz que se revisa a mano. Sin datos de personas.
 */
type Celda = { vista: string; tema: string; desborde: number; encabezado: string; http: string[]; consola: string[] };
type Fila = { ruta: string; urlFinal: string; cargaHttp: string[]; cargaConsola: string[]; celdas: Celda[] };

test('recorrido 3 viewports × 2 temas con sesión real', async ({ page }) => {
  test.setTimeout(90 * 60_000);
  const rutas = JSON.parse(readFileSync(process.env['RUTAS_ARCHIVO'] ?? '/tmp/rutas.json', 'utf8')) as string[];
  const capturas = process.env['CAPTURAS_DIR'] ?? '/tmp/capturas-3x2';
  mkdirSync(capturas, { recursive: true });
  const filas: Fila[] = [];
  let http: string[] = [];
  let consola: string[] = [];
  page.on('response', (r) => {
    if (r.status() >= 400)
      http.push(`${r.request().method()} ${new URL(r.url()).pathname.replace(/[0-9a-f]{8}-[0-9a-f-]{27}/g, '<uuid>')} → ${r.status()}`);
  });
  page.on('console', (m) => {
    if (m.type() === 'error') consola.push(m.text().slice(0, 160));
  });
  await ingresar(page, operador(process.env['OP_PREFIJO'] ?? 'OP_ADM'));
  for (const ruta of rutas) {
    const fila: Fila = { ruta, urlFinal: '', cargaHttp: [], cargaConsola: [], celdas: [] };
    http = [];
    consola = [];
    await ir(page, ruta);
    await page.waitForLoadState('networkidle', { timeout: 15_000 }).catch(() => undefined);
    await page.waitForTimeout(800);
    fila.urlFinal = new URL(page.url()).pathname;
    fila.cargaHttp = [...new Set(http)];
    fila.cargaConsola = [...new Set(consola)];
    const base = ruta.replace(/\//g, '_').replace(/^_/, '') || 'raiz';
    for (const v of VISTAS) {
      for (const tema of ['light', 'dark'] as const) {
        http = [];
        consola = [];
        await page.setViewportSize({ width: v.width, height: v.height });
        await page.emulateMedia({ colorScheme: tema });
        await page.waitForTimeout(350);
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
        const encabezado = ((await page.locator('h1').first().textContent({ timeout: 800 }).catch(() => '')) ?? '').trim().slice(0, 80);
        await page.screenshot({ path: `${capturas}/${base}-${v.nombre}-${tema}.png`, fullPage: true, animations: 'disabled' });
        fila.celdas.push({ vista: v.nombre, tema, desborde, encabezado, http: [...http], consola: [...consola] });
      }
    }
    filas.push(fila);
  }
  writeFileSync(process.env['MATRIZ_SALIDA'] ?? '/tmp/matriz-3x2.json', JSON.stringify(filas, null, 1));
});
