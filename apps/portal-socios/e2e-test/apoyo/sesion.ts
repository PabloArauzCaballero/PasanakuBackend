import { readFileSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { expect, type Page } from '@playwright/test'
import { requerido } from './entorno'
import { codigoTotp, decodificarBase32, ventanaDe } from './totp'
import type { Vigia } from './vigia'

// La ultima ventana TOTP usada se guarda en un archivo temporal, no en una variable: Playwright reinicia el worker
// despues de cada prueba que falla, asi que una variable (del modulo o de `globalThis`) volvia a cero y el ingreso
// siguiente reusaba la ventana del anterior; el servidor, con razon, rechazaba el codigo repetido (TEST 2026-12-08).
// En el archivo va SOLO el numero de ventana (publico: es el reloj dividido por 30), nunca la semilla ni el codigo.
const ARCHIVO_VENTANA = join(tmpdir(), 'portal-socios-e2e-test-ultima-ventana-totp')
const ultimaVentana = (): number => {
  try {
    return Number(readFileSync(ARCHIVO_VENTANA, 'utf8')) || -1
  } catch {
    return -1
  }
}
const MARGEN_MS = 3_000

/**
 * El código TOTP de una ventana que todavía no se usó en esta corrida y a la que le quedan al menos 3 s. El servidor no
 * acepta dos veces el mismo código (ni el mismo paso de 30 s) para el ingreso y para el step-up del retiro: se espera,
 * por condición (no con un sueño fijo), a que cambie la ventana. El código nunca se imprime.
 */
export async function codigoNuevo(): Promise<string> {
  const clave = decodificarBase32(requerido('PORTAL_TEST_TOTP_SEMILLA'))
  const usable = () => {
    const ahora = Date.now()
    return ventanaDe(ahora) !== ultimaVentana() && ventanaDe(ahora + MARGEN_MS) === ventanaDe(ahora)
  }
  await expect.poll(usable, { timeout: 45_000, intervals: [250], message: 'esperando una ventana TOTP nueva' }).toBe(true)
  const ahora = Date.now()
  writeFileSync(ARCHIVO_VENTANA, String(ventanaDe(ahora)))
  return codigoTotp(clave, ahora)
}

/**
 * CU-04 del portal, de verdad: correo y clave de la cuenta de prueba, y el código de la aplicación de autenticación
 * si el servidor lo pide (AP-CU04-03 → segundo paso). Devuelve el token de acceso, que solo se usa para pedidos de
 * contrato desde la prueba; no se imprime. El refresco inicial sin cookie (401) y el pedido del factor (422) son
 * parte del camino y se declaran.
 */
export async function iniciarSesion(page: Page, vigia: Vigia): Promise<string> {
  // El cuerpo NO se puede leer de `waitForResponse`: el ingreso navega enseguida y Chromium descarta el cuerpo
  // («Response body is not available for a response that was navigated away from», TEST 2026-12-08). Se toma en el
  // camino: `route.fetch()` hace el pedido REAL al backend, se lee el token y `route.fulfill({ response })` le entrega
  // a la página la MISMA respuesta. No es un doble: nada se inventa ni se altera.
  let token = ''
  const esIngreso = (url: URL) => url.pathname.endsWith('/sesiones')
  await page.route(esIngreso, async (ruta) => {
    if (ruta.request().method() !== 'POST') return ruta.continue()
    const respuesta = await ruta.fetch()
    if (respuesta.ok()) token = ((await respuesta.json()) as { tokenAcceso?: string }).tokenAcceso ?? token
    return ruta.fulfill({ response: respuesta })
  })
  await vigia.permitiendo([401, 422], async () => {
    await page.goto('/ingreso')
    await page.getByLabel('Correo').fill(requerido('PORTAL_TEST_CORREO'))
    await page.getByLabel('Clave', { exact: true }).fill(requerido('PORTAL_TEST_CLAVE'))
    await page.getByRole('button', { name: 'Continuar' }).click()
    const codigo = page.getByLabel(/Código de 6 dígitos/).first()
    await expect(codigo.or(page.getByRole('navigation').first())).toBeVisible()
    if (await codigo.isVisible()) await codigo.fill(await codigoNuevo())
    await expect(page).not.toHaveURL(/\/ingreso/)
  })
  await page.unroute(esIngreso)
  expect(token, 'el ingreso no devolvió un token de acceso').not.toBe('')
  return token
}
