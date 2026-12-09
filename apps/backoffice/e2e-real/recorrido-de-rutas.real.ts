import { readFileSync, writeFileSync } from 'node:fs';
import { test } from '@playwright/test';
import { ingresar, ir, operador } from './apoyo';

/**
 * H2.S0 · Recorrido de las rutas estáticas del backoffice contra el stack LOCAL REAL (sesión real con TOTP, sin `page.route`
 * salvo la meta del gateway que ya usa `ingresar`). Por ruta registra: URL final, encabezado visible, respuestas ≥ 400 y errores
 * de consola. No decide nada: genera la matriz que se clasifica a mano (regla 80.4). Entradas por entorno: `RUTAS_ARCHIVO` (JSON
 * con la lista, generado por `scripts` del trabajo) y `MATRIZ_SALIDA` (dónde escribir el resultado). Sin datos de personas.
 */
type Fila = {
  ruta: string;
  urlFinal: string;
  encabezado: string;
  http: string[];
  consola: string[];
};

test('recorrido de las rutas del backoffice con sesión real', async ({ page }) => {
  test.setTimeout(30 * 60_000);
  const rutas = JSON.parse(
    readFileSync(process.env['RUTAS_ARCHIVO'] ?? '/tmp/rutas.json', 'utf8'),
  ) as string[];
  const filas: Fila[] = [];
  let actual: Fila | undefined;
  page.on('response', (r) => {
    if (actual && r.status() >= 400)
      actual.http.push(
        `${r.request().method()} ${new URL(r.url()).pathname.replace(/[0-9a-f]{8}-[0-9a-f-]{27}/g, '<uuid>')} → ${r.status()}`,
      );
  });
  page.on('console', (m) => {
    if (actual && m.type() === 'error') actual.consola.push(m.text().slice(0, 160));
  });
  await ingresar(page, operador(process.env['OP_PREFIJO'] ?? 'OP_ADM'));
  for (const ruta of rutas) {
    actual = { ruta, urlFinal: '', encabezado: '', http: [], consola: [] };
    await ir(page, ruta);
    await page.waitForLoadState('networkidle', { timeout: 15_000 }).catch(() => undefined);
    await page.waitForTimeout(1_200);
    actual.urlFinal = new URL(page.url()).pathname;
    actual.encabezado = (
      (await page
        .locator('h1')
        .first()
        .textContent({ timeout: 1_000 })
        .catch(() => '')) ?? ''
    )
      .trim()
      .slice(0, 80);
    filas.push(actual);
  }
  actual = undefined;
  writeFileSync(
    process.env['MATRIZ_SALIDA'] ?? '/tmp/matriz-rutas.json',
    JSON.stringify(filas, null, 1),
  );
});
