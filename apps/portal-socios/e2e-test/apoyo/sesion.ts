import { expect, type Page } from '@playwright/test'
import { requerido } from './entorno'
import { codigoTotp, decodificarBase32, ventanaDe } from './totp'
import type { Vigia } from './vigia'

let ultimaVentana = -1

/**
 * El código TOTP de una ventana que todavía no se usó en esta corrida. El servidor no acepta dos veces el mismo
 * código (ni el mismo paso de 30 s) para el ingreso y para el step-up del retiro: se espera, por condición (no con
 * un sueño fijo), a que cambie la ventana. El código nunca se imprime.
 */
export async function codigoNuevo(): Promise<string> {
  const clave = decodificarBase32(requerido('PORTAL_TEST_TOTP_SEMILLA'))
  await expect.poll(() => ventanaDe(Date.now()) !== ultimaVentana, { timeout: 45_000, intervals: [250], message: 'esperando una ventana TOTP nueva' }).toBe(true)
  const ahora = Date.now()
  ultimaVentana = ventanaDe(ahora)
  return codigoTotp(clave, ahora)
}

/**
 * CU-04 del portal, de verdad: correo y clave de la cuenta de prueba, y el código de la aplicación de autenticación
 * si el servidor lo pide (AP-CU04-03 → segundo paso). Devuelve el token de acceso, que solo se usa para pedidos de
 * contrato desde la prueba; no se imprime. El refresco inicial sin cookie (401) y el pedido del factor (422) son
 * parte del camino y se declaran.
 */
export async function iniciarSesion(page: Page, vigia: Vigia): Promise<string> {
  // El cuerpo se lee EN CUANTO llega la respuesta que trae el token (no en un manejador suelto que compite con la
  // navegación): `waitForResponse` fija cuál es y `.json()` se encadena de inmediato. Si no se puede leer, falla fuerte.
  const respuesta = page.waitForResponse((r) => r.request().method() === 'POST' && new URL(r.url()).pathname.endsWith('/sesiones') && r.ok())
  const token = respuesta.then(async (r) => ((await r.json()) as { tokenAcceso?: string }).tokenAcceso ?? '')
  token.catch(() => undefined)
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
  const valor = await token
  expect(valor, 'el ingreso no devolvió un token de acceso').not.toBe('')
  return valor
}
