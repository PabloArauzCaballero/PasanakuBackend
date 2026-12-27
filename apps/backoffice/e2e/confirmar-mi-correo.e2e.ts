import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed } from './apoyo/red'

/**
 * CU-194 · quien ingresa sin haber confirmado nunca su correo lo confirma antes de llegar al tablero; si el correo falla,
 * puede seguir.
 *
 * DOBLE DECLARADO (regla 65): la sesión, el autenticador y las tres rutas de `/sesion/correo` se contestan acá, con
 * estado; el resto es Prism. Datos sintéticos. No prueba el envío real.
 *
 * Capturas en `.playwright/` (fuera del repositorio, regla 95.7.1): 3 tamaños × 2 temas, y el error.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TOKEN = `e2e.${Buffer.from(JSON.stringify({ permisos: [], rol: 'oficial', sub: 'e2e-correo' })).toString('base64url')}.firma`
const DESTINO = 'o***@ejemplo.test'

async function doble(page: Page, correoCaido = false): Promise<void> {
  let confirmado = false
  await page.route('**/api/v1/sesion/refrescar', (r) => r.fulfill({ json: { acceso: TOKEN, permisos: [], rol: 'oficial' } }))
  await page.route('**/api/v1/sesion/factores/totp', (r) => r.fulfill({ json: { confirmado: true } }))
  await page.route('**/api/v1/sesion/correo', (r) => r.fulfill({ json: { confirmado, destinoEnmascarado: DESTINO } }))
  await page.route('**/api/v1/sesion/correo/codigo', (r) =>
    correoCaido
      ? r.fulfill({ status: 422, json: { codigo: 'AP-CU01-07', mensaje: 'fallo', trazaId: 'e2e' } })
      : r.fulfill({ status: 202, json: { verificacionId: 'c1000000-0000-4000-8000-0000000000c1', destinoEnmascarado: DESTINO, expiraEn: new Date(Date.now() + 600_000).toISOString() } }),
  )
  await page.route('**/api/v1/sesion/correo/confirmacion', (r) => {
    if ((r.request().postDataJSON() as { codigo: string }).codigo !== '123456') return r.fulfill({ status: 422, json: { codigo: 'AP-CU01-09', mensaje: 'no', trazaId: 'e2e' } })
    confirmado = true
    return r.fulfill({ json: { confirmado: true } })
  })
}

test.describe('CU-194 · confirmar el correo al ingresar', () => {
  test('pide el código, rechaza el equivocado y con el correcto entra', async ({ page }) => {
    const red = vigilarRed(page)
    await doble(page)
    await page.goto('/tablero')
    await page.waitForURL(/\/ingreso\/correo\?volverA=%2Ftablero$/)
    await expect(page.getByRole('button', { name: 'Seguir y confirmarlo la próxima vez' })).toHaveCount(0)
    await page.getByRole('button', { name: 'Enviarme el código' }).click()
    const campo = page.getByLabel('Código de 6 dígitos que te llegó por correo')
    await campo.fill('000000')
    await page.keyboard.press('Enter')
    await expect(page.getByText('Ese código no es correcto o ya no sirve.')).toBeVisible()
    await campo.fill('123456')
    await page.getByRole('button', { name: 'Confirmar mi correo' }).click()
    await page.waitForURL(/\/tablero$/)
    await expect(page.locator('#contenido')).toBeVisible()
    await afirmarRed(red, [{ estado: 422, metodo: 'POST', ruta: /\/sesion\/correo\/confirmacion$/, codigo: 'AP-CU01-09', motivo: 'código equivocado a propósito' }])
  })

  test('si el correo no sale, lo dice y deja entrar', async ({ page }) => {
    const red = vigilarRed(page)
    await doble(page, true)
    await page.goto('/tablero')
    await page.getByRole('button', { name: 'Enviarme el código' }).click()
    await expect(page.getByRole('alert')).toContainText('No pudimos mandarte el correo')
    await page.getByRole('button', { name: 'Seguir y confirmarlo la próxima vez' }).click()
    await page.waitForURL(/\/tablero$/)
    await afirmarRed(red, [{ estado: 422, metodo: 'POST', ruta: /\/sesion\/correo\/codigo$/, codigo: 'AP-CU01-07', motivo: 'correo caído a propósito' }])
  })

  for (const vp of VIEWPORTS) {
    for (const tema of ['claro', 'oscuro'] as const) {
      test(`capturas · ${vp.nombre} · ${tema}`, async ({ page }) => {
        await page.setViewportSize({ width: vp.width, height: vp.height })
        await page.emulateMedia({ colorScheme: tema === 'oscuro' ? 'dark' : 'light', reducedMotion: 'reduce' })
        await doble(page)
        const capturar = async (paso: string) => {
          expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), 'sin scroll horizontal').toBe(true)
          await page.screenshot({ path: `../../.playwright/correo-capturas/${paso}-${vp.nombre}-${tema}.png`, fullPage: true })
        }
        await page.goto('/tablero')
        await expect(page.getByRole('button', { name: 'Enviarme el código' })).toBeVisible()
        await capturar('pedir')
        await page.getByRole('button', { name: 'Enviarme el código' }).click()
        await page.getByLabel('Código de 6 dígitos que te llegó por correo').fill('000000')
        await page.getByRole('button', { name: 'Confirmar mi correo' }).click()
        await expect(page.getByText('Ese código no es correcto o ya no sirve.')).toBeVisible()
        await capturar('error')
      })
    }
  }
})
