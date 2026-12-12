import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed } from './apoyo/red'

/**
 * L2 · owner's decision: an operator without a confirmed TOTP cannot reach the shell; the enrolment screen shows the QR
 * and lets them go on only after the first code is confirmed.
 *
 * DECLARED TEST DOUBLE (rule 65): the rest of the API is Prism (`@aportaya/simulado`), which has no state. The session
 * restore (`/sesion/refrescar`) and the three TOTP calls are answered here, with state, so that `GET
 * /sesion/factores/totp` says `confirmado: false` until the confirmation is accepted. The seed is SYNTHETIC (RFC 6238
 * test vector). Verified against the double, not against the real identity service.
 *
 * Screenshots go to `.playwright/` (git-ignored, rule 95.7.1): 3 viewports × 2 themes of the QR step.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const CAPTURAS = '../../.playwright/l2-capturas'
const TOKEN = `e2e.${Buffer.from(JSON.stringify({ permisos: [], rol: 'oficial', sub: 'e2e-l2' })).toString('base64url')}.firma`
const SEMILLA = 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ'
const FACTOR = {
  factorId: 'f1000000-0000-4000-8000-0000000000f1',
  semilla: SEMILLA,
  uriOtpauth: `otpauth://totp/AportaYa%3AE2E-SINTETICO?secret=${SEMILLA}&issuer=AportaYa&algorithm=SHA1&digits=6&period=30`,
}

/** The stateful double of the holder's TOTP. Returns what the screen sent, for the assertions. */
async function dobleDelTotp(page: Page): Promise<{ confirmaciones: unknown[] }> {
  let confirmado = false
  const confirmaciones: unknown[] = []
  await page.route('**/api/v1/sesion/refrescar', (r) => r.fulfill({ status: 200, json: { acceso: TOKEN, permisos: [], rol: 'oficial' } }))
  await page.route('**/api/v1/sesion/factores/totp', (r) =>
    r.request().method() === 'GET' ? r.fulfill({ status: 200, json: { confirmado } }) : r.fulfill({ status: 201, json: FACTOR }),
  )
  await page.route(`**/api/v1/sesion/factores/totp/${FACTOR.factorId}/confirmacion`, (r) => {
    const cuerpo = r.request().postDataJSON() as { codigo: string }
    confirmaciones.push(cuerpo)
    if (cuerpo.codigo === '000000') return r.fulfill({ status: 422, json: { codigo: 'AP-CU04-04', mensaje: 'no coincide', trazaId: 'e2e' } })
    confirmado = true
    return r.fulfill({ status: 200, json: { factorId: FACTOR.factorId, confirmadoEn: new Date().toISOString() } })
  })
  return { confirmaciones }
}

test.describe('L2 · autenticador obligatorio al ingresar', () => {
  test('sin TOTP no se llega al tablero; con el QR y el primer código, sí', async ({ page }) => {
    const red = vigilarRed(page)
    const doble = await dobleDelTotp(page)

    await page.goto('/tablero')
    await page.waitForURL(/\/ingreso\/autenticador\?volverA=%2Ftablero$/)
    await expect(page.getByRole('heading', { name: 'Activá tu autenticador para seguir' })).toBeVisible()
    await expect(page.locator('#contenido')).toHaveCount(0)

    await page.getByRole('button', { name: 'Generar mi código QR' }).click()
    await expect(page.getByRole('img', { name: 'Código QR para registrar tu aplicación de autenticación' })).toBeVisible()
    await expect(page.getByText(SEMILLA)).toBeVisible()

    const campo = page.getByLabel('Código de 6 dígitos que muestra tu aplicación')
    await campo.fill('000000')
    await page.getByRole('button', { name: 'Activar mi autenticador' }).click()
    await expect(page.getByText('Ese código no coincide con el QR nuevo')).toBeVisible()
    await expect(page).toHaveURL(/\/ingreso\/autenticador/)

    await campo.fill('287082')
    await page.getByRole('button', { name: 'Activar mi autenticador' }).click()
    await page.waitForURL(/\/tablero$/)
    await expect(page.locator('#contenido')).toBeVisible()
    expect(doble.confirmaciones).toEqual([{ codigo: '000000' }, { codigo: '287082' }])

    await afirmarRed(red, [
      { estado: 422, metodo: 'POST', ruta: /\/sesion\/factores\/totp\/[^/]+\/confirmacion$/, codigo: 'AP-CU04-04', motivo: 'código equivocado a propósito' },
    ])
  })

  for (const vp of VIEWPORTS) {
    for (const tema of ['claro', 'oscuro'] as const) {
      test(`captura del QR · ${vp.nombre} · ${tema}`, async ({ page }) => {
        await page.setViewportSize({ width: vp.width, height: vp.height })
        await page.emulateMedia({ colorScheme: tema === 'oscuro' ? 'dark' : 'light', reducedMotion: 'reduce' })
        const red = vigilarRed(page)
        await dobleDelTotp(page)

        await page.goto('/tablero')
        await page.waitForURL(/\/ingreso\/autenticador/)
        await page.getByRole('button', { name: 'Generar mi código QR' }).click()
        await expect(page.getByRole('img', { name: 'Código QR para registrar tu aplicación de autenticación' })).toBeVisible()
        await expect(page.getByRole('button', { name: 'Activar mi autenticador' })).toBeVisible()
        const sinDesborde = await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)
        expect(sinDesborde, 'sin scroll horizontal').toBe(true)
        await page.screenshot({ path: `${CAPTURAS}/autenticador-qr-${vp.nombre}-${tema}.png`, fullPage: true })
        await afirmarRed(red, [])
      })
    }
  }
})
