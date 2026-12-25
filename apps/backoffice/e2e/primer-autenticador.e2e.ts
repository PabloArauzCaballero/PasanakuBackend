import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed } from './apoyo/red'

/**
 * CU-194 y CU-195 · Primer ingreso de un operador sin autenticador: clave → código del correo → QR → códigos de respaldo.
 *
 * DOBLE DECLARADO (regla 65): el ingreso y las tres llamadas de enrolamiento se responden acá con las formas del contrato
 * (`identidad.yaml` 2.7.0); el resto es Prism. Datos sintéticos. Las capturas van a `.playwright/` (no se versionan).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const CAPTURAS = '../../.playwright/backoffice/visual/e12-autenticador'
const PERMISO = 'permiso-sintetico-de-enrolamiento-0001'
const SEMILLA = 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ'
const FACTOR = { factorId: 'f1000000-0000-4000-8000-0000000000f1', semilla: SEMILLA, uriOtpauth: `otpauth://totp/AportaYa%3ASINTETICO?secret=${SEMILLA}&issuer=AportaYa&algorithm=SHA1&digits=6&period=30` }
const CODIGOS = Array.from({ length: 10 }, (_, i) => `${i}A2B-C3D4-E5F6-G7H8-J9K0-M1N${i}`)

async function doble(page: Page): Promise<void> {
  await page.route('**/api/v1/sesion/refrescar', (r) => r.fulfill({ status: 401, json: { codigo: 'AP-SEG-01', mensaje: 'sin sesion', trazaId: 'e2e' } }))
  await page.route('**/api/v1/sesiones', (r) => {
    const cuerpo = r.request().postDataJSON() as { codigoCorreo?: string }
    return cuerpo.codigoCorreo
      ? r.fulfill({ status: 200, json: { requiereFactorAdicional: true, dispositivoConfiable: false, enrolamiento: { token: PERMISO, venceEn: '2026-12-25T12:10:00Z' } } })
      : r.fulfill({ status: 422, json: { codigo: 'AP-CU04-14', mensaje: 'codigo enviado', trazaId: 'e2e' } })
  })
  await page.route('**/api/v1/cuenta/invitacion/factor', (r) => r.fulfill({ status: 201, json: FACTOR }))
  await page.route('**/api/v1/cuenta/invitacion/completar', (r) => r.fulfill({ status: 200, json: { alcance: 'ENROLAR', sesionesCerradas: 0, codigosDeRespaldo: CODIGOS } }))
}

async function recorrer(page: Page, foto: (paso: string) => Promise<unknown>): Promise<void> {
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill('operador@example.test')
  await page.locator('input[type="password"]').fill('clave-sintetica-1')
  await page.getByRole('button', { name: 'Continuar' }).click()
  await expect(page.getByText('Tu cuenta todavía no tiene autenticador')).toBeVisible()
  await foto('1-correo')
  await page.getByLabel('Código del correo').fill('123456')
  await expect(page.getByRole('heading', { name: 'Activá tu autenticador' })).toBeFocused()
  await page.getByRole('button', { name: 'Generar mi código QR' }).click()
  await expect(page.getByRole('img', { name: 'Código QR para registrar tu aplicación de autenticación' })).toBeVisible()
  await expect(page.getByText(SEMILLA)).toBeVisible()
  await foto('2-qr')
  await page.getByLabel('Código de 6 dígitos que muestra tu aplicación').fill('287082')
  await page.getByRole('button', { name: 'Activar mi autenticador' }).click()
  await expect(page.getByRole('heading', { name: 'Guardá tus códigos de respaldo' })).toBeVisible()
  await expect(page.getByText(CODIGOS[9]!)).toBeVisible()
  await foto('3-respaldo')
}

test.describe('E12 · primer autenticador al ingresar', () => {
  test('sin autenticador se activa desde el ingreso y los códigos se muestran una sola vez', async ({ page }) => {
    const red = vigilarRed(page)
    await doble(page)
    await recorrer(page, async () => undefined)
    const seguir = page.getByRole('button', { name: 'Ingresar con mi autenticador' })
    await expect(seguir).toBeDisabled()
    const [descarga] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: 'Descargar' }).click()])
    expect(descarga.suggestedFilename()).toBe('aportaya-codigos-de-respaldo.txt')
    await page.getByText('Ya guardé mis códigos en un lugar seguro').click()
    await seguir.click()
    await expect(page.getByText('Ingresá con tu clave y el código que muestra tu aplicación')).toBeVisible()
    await expect(page.getByText(CODIGOS[0]!)).toHaveCount(0)
    await expect(page).toHaveURL(/\/ingreso$/)
    await afirmarRed(red, [
      { estado: 422, metodo: 'POST', ruta: /\/sesiones$/, codigo: 'AP-CU04-14', motivo: 'primer paso del enrolamiento' },
      { estado: 401, metodo: 'POST', ruta: /\/sesion\/refrescar$/, codigo: 'AP-SEG-01', motivo: 'no hay sesión anterior que restaurar' },
    ])
  })

  for (const vp of VIEWPORTS) {
    for (const tema of ['claro', 'oscuro'] as const) {
      test(`código de respaldo en el ingreso y en Mi perfil · ${vp.nombre} · ${tema}`, async ({ page }) => {
        await page.setViewportSize({ width: vp.width, height: vp.height })
        await page.emulateMedia({ colorScheme: tema === 'oscuro' ? 'dark' : 'light' })
        const token = `e2e.${Buffer.from(JSON.stringify({ permisos: [], rol: 'oficial', sub: 'e2e-e12' })).toString('base64url')}.firma`
        await page.route('**/api/v1/sesion/refrescar', (r) => r.fulfill({ status: 401, json: { codigo: 'AP-SEG-01', mensaje: 'sin sesion', trazaId: 'e2e' } }))
        await page.route('**/api/v1/sesion/factores/totp', (r) => r.fulfill({ json: { confirmado: true, codigosDeRespaldoDisponibles: 2 } }))
        await page.route('**/api/v1/sesiones', (r) => {
          const cuerpo = r.request().postDataJSON() as { factor?: { tipo: string } }
          return cuerpo.factor?.tipo === 'RESPALDO'
            ? r.fulfill({ json: { tokenAcceso: token, requiereFactorAdicional: false, dispositivoConfiable: false } })
            : r.fulfill({ status: 422, json: { codigo: 'AP-CU04-03', mensaje: 'falta', trazaId: 'e2e' } })
        })
        const foto = async (paso: string) => {
          expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), 'sin desborde horizontal').toBe(true)
          await page.screenshot({ path: `${CAPTURAS}/${paso}-${vp.nombre}-${tema}.png`, fullPage: true })
        }
        await page.goto('/ingreso?volverA=%2Fperfil%2Fautenticador')
        await page.getByLabel('Correo o teléfono').fill('operador@example.test')
        await page.locator('input[type="password"]').fill('clave-sintetica-1')
        await page.getByRole('button', { name: 'Continuar' }).click()
        await page.getByRole('button', { name: 'Usar un código de respaldo' }).click()
        await page.getByLabel('Código de respaldo').fill(CODIGOS[0]!)
        await foto('4-ingreso-respaldo')
        await page.getByRole('button', { name: 'Entrar', exact: true }).click()
        await page.waitForURL(/\/perfil\/autenticador$/)
        await expect(page.getByText('Te quedan 2 códigos sin usar')).toBeVisible()
        await foto('5-perfil')
      })
    }
  }

  for (const vp of VIEWPORTS) {
    for (const tema of ['claro', 'oscuro'] as const) {
      test(`capturas · ${vp.nombre} · ${tema}`, async ({ page }) => {
        await page.setViewportSize({ width: vp.width, height: vp.height })
        await page.emulateMedia({ colorScheme: tema === 'oscuro' ? 'dark' : 'light' })
        await doble(page)
        await recorrer(page, async (paso) => {
          expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), 'sin desborde horizontal').toBe(true)
          await page.screenshot({ path: `${CAPTURAS}/${paso}-${vp.nombre}-${tema}.png`, fullPage: true })
        })
      })
    }
  }
})
