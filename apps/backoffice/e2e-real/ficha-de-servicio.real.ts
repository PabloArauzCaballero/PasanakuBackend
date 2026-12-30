import { expect, test } from '@playwright/test'
import { ingresar, ir, operador, vigilar } from './apoyo'

/**
 * L7 H4.S1.M5 · la ficha de un servicio contra `auditoria` REAL, sin `page.route` de datos. Pide la pila local completa y un
 * operador sintético con `TABLERO_SISTEMAS_VER` en `OPS_CORREO`, `OPS_CLAVE` y `OPS_SEMILLA`. Se corre con
 * `PROXY_REAL=proxy.stack-local.json yarn playwright test -c playwright.real.config.ts ficha-de-servicio`.
 */
test('la ficha de kyc llega del servicio levantado', async ({ page }) => {
  const observado = vigilar(page)
  await ingresar(page, operador('OPS'))
  await ir(page, '/sistemas/servicios')

  await page.getByRole('searchbox', { name: 'Buscar' }).fill('kyc')
  const respuesta = page.waitForResponse((r) => r.url().endsWith('/indicadores/operacion/servicios/kyc'))
  await page.getByRole('button', { name: 'Ver la ficha de kyc' }).click()
  const llegada = await respuesta
  expect(llegada.status()).toBe(200)
  const ficha = (await llegada.json()) as { id: string; esquema: string; rolDeBase: string; prefijos: string[] }

  expect(ficha.id).toBe('kyc')
  const cajon = page.getByRole('dialog')
  await expect(cajon).toContainText(ficha.esquema)
  await expect(cajon).toContainText(ficha.rolDeBase)
  await expect(cajon).toContainText(ficha.prefijos[0]!)
  await page.screenshot({ path: '../../.playwright/backoffice-real/ficha-kyc.png', animations: 'disabled' })

  // La ficha de cada servicio del listado existe en el servidor: ninguna es un 404.
  expect(observado.malas.filter((m) => m.includes('/indicadores/operacion'))).toEqual([])
  expect(observado.errores.filter((e) => e.includes('indicadores'))).toEqual([])
})
