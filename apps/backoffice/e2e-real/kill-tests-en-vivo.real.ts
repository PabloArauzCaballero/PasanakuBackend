import { mkdirSync, writeFileSync } from 'node:fs';
import { expect, test } from '@playwright/test';
import { capturar3x2, ingresar, ir, operador, vigilar } from './apoyo';

/**
 * Los kill-tests de `backoffice-como-atlas` (H7.S1.M3) y `backoffice-correccion-y-atlas` (H6.S1.M3) contra el backoffice
 * DESPLEGADO, con el operador sintético real (`playwright.test-vivo.config.ts`). Solo lectura: no guarda ni confirma nada.
 */
test('kill-tests del backoffice en TEST', async ({ page }) => {
  test.setTimeout(10 * 60_000);
  const carpeta = `${process.env['CAPTURAS_DIR'] ?? '/tmp/capturas'}/kill`;
  mkdirSync(carpeta, { recursive: true });
  await ingresar(page, operador('OP_ADM'));
  const estado = vigilar(page);

  await test.step('como-atlas: la ficha de una tabla tiene las cuatro pestañas y «Editar ficha» lleva a un formulario', async () => {
    await ir(page, '/tablero/catalogo-de-datos/aportes/pago');
    for (const p of ['Vista general', 'Columnas', 'Operaciones', 'Gobierno']) await expect(page.getByRole('tab', { name: new RegExp(`^${p}`) })).toBeVisible();
    await capturar3x2(page, carpeta, 'ficha-de-tabla');
    for (const p of ['Columnas', 'Operaciones', 'Gobierno', 'Vista general']) {
      await page.getByRole('tab', { name: new RegExp(`^${p}`) }).click();
      await expect(page.getByRole('tab', { name: new RegExp(`^${p}`) })).toHaveAttribute('aria-selected', 'true');
    }
    const editar = page.getByRole('link', { name: 'Editar ficha' }).or(page.getByRole('button', { name: 'Editar ficha' }));
    await expect(editar.first()).toBeVisible();
  });

  await test.step('corrección: tres pantallas con datos muestran filas', async () => {
    for (const r of ['/sistemas/permisos-internos', '/sistemas/operaciones', '/sistemas/servicios']) {
      await ir(page, r);
      await expect.poll(() => page.locator('tbody tr').count(), { message: r }).toBeGreaterThan(2);
    }
  });

  await test.step('corrección: tres pantallas sin datos orientan, no quedan en blanco', async () => {
    for (const [r, t] of [
      ['/operacion/reversos', 'No hay reversos en estos estados.'],
      ['/operacion/desembolsos', 'No hay desembolsos en estos estados.'],
      ['/operacion/reclamos', 'No hay reclamos en estos estados.'],
    ] as const) {
      await ir(page, r);
      await expect(page.getByText(t)).toBeVisible();
    }
  });

  await test.step('corrección: los botones hacen algo', async () => {
    await ir(page, '/sistemas/servicios');
    const pedido = page.waitForResponse((x) => x.url().includes('/api/v1/') && x.request().method() === 'GET');
    await page.getByRole('button', { name: 'Actualizar' }).click();
    expect((await pedido).status()).toBe(200);
  });

  writeFileSync(`${carpeta}/consola-y-red.json`, JSON.stringify(estado, null, 1));
  expect(estado.malas, 'respuestas ≥ 400').toEqual([]);
  expect(estado.errores, 'errores de consola').toEqual([]);
});
