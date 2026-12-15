import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * L3 (2026-12-12) · registrar una cuenta de servicio ELIGIÉNDOLA de la lista de candidatas, sin pegar un UUID.
 * **Backend simulado, declarado** (regla 65): `page.route` responde `GET /cuentas-servicio/candidatas` (identidad 2.4.0,
 * este PR), el listado, el step-up v2 y el `POST /cuentas-servicio` con datos SINTÉTICOS con la forma del contrato.
 * Prueba la interfaz, no al servicio (ese está en `CU136CandidatasTest` contra PostgreSQL real).
 * Capturas en `.playwright/backoffice/visual/cuentas-registro/` (gitignored, regla 95.7.1).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'USUARIOS_INTERNOS_GESTIONAR']
const EVIDENCIA = 'v2.'.padEnd(40, 'e')
const ETIQUETA_CODIGO = 'Código de 6 dígitos de tu aplicación de autenticación'
const ENTREGAS = { usuarioId: '0b10c0e0-0000-4000-8000-00000000e001', codigoPublico: 'SVCENTREGAS', rolCodigo: 'SERVICIO_ENTREGAS' }
const GRUPOS = { usuarioId: '0b10c0e0-0000-4000-8000-00000000e002', codigoPublico: 'SVCGRUPOS', rolCodigo: 'SERVICIO_GRUPOS' }

type Doble = { candidatas: { status: number; cuerpo: unknown }; alta: { status: number; cuerpo: unknown }; altas: unknown[]; consola: string[] }

async function abrir(page: Page, doble: Doble): Promise<void> {
  const json = (status: number, cuerpo: unknown) => ({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  page.on('console', (m) => {
    if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) doble.consola.push(m.text())
  })
  await page.route(/\/cuentas-servicio(\?.*)?$/, (r) => {
    if (r.request().method() !== 'POST') return r.fulfill(json(200, []))
    doble.altas.push(r.request().postDataJSON())
    return r.fulfill(json(doble.alta.status, doble.alta.cuerpo))
  })
  await page.route(/\/cuentas-servicio\/candidatas$/, (r) => r.fulfill(json(doble.candidatas.status, doble.candidatas.cuerpo)))
  await page.route(/\/sesiones\/desafios$/, (r) => r.fulfill(json(201, { desafioId: 'd1', expiraEn: '2027-01-01T10:05:00Z' })))
  await page.route(/\/sesiones\/desafios\/d1\/verificacion$/, (r) => r.fulfill(json(200, { evidencia: EVIDENCIA, expiraEn: '2027-01-01T10:05:00Z', jti: 'j1' })))
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, '/sistemas/cuentas-de-servicio')
  await page.getByRole('button', { name: 'Registrar cuenta' }).first().click()
  await expect(page.getByRole('dialog')).toBeVisible()
}
const doble = (candidatas: Doble['candidatas'], alta: Doble['alta'] = { status: 201, cuerpo: {} }): Doble => ({ candidatas, alta, altas: [], consola: [] })

async function completar(page: Page): Promise<void> {
  await page.getByLabel('Cuenta a registrar').selectOption({ label: 'SVCGRUPOS · SERVICIO_GRUPOS' })
  await page.getByLabel('Nombre').fill('Servicio de grupos')
  await page.getByLabel('Vence el').fill('2027-02-01')
  await page.getByLabel('Motivo').fill('Alta de la cuenta de grupos')
  await page.getByLabel(ETIQUETA_CODIGO).fill('123456')
}

test('correcto: elige la candidata del selector y el alta lleva su usuarioId', async ({ page }) => {
  const d = doble({ status: 200, cuerpo: [ENTREGAS, GRUPOS] }, { status: 201, cuerpo: { cuentaId: '0b10c0e0-0000-4000-8000-00000000c009', usuarioId: GRUPOS.usuarioId, rolCodigo: 'SERVICIO_GRUPOS', venceEn: '2027-02-01T23:59:59Z' } })
  await abrir(page, d)
  await expect(page.getByLabel('Identificador de la cuenta (usuario)')).toHaveCount(0)
  await completar(page)
  await page.getByRole('button', { name: 'Registrar', exact: true }).click()
  await expect(page.getByText('La cuenta quedó registrada.')).toBeVisible()
  expect(d.altas).toEqual([{ usuarioId: GRUPOS.usuarioId, nombre: 'Servicio de grupos', venceEn: '2027-02-01T23:59:59Z', motivo: 'Alta de la cuenta de grupos', evidenciaMfa: EVIDENCIA }])
  expect(d.consola).toEqual([])
})

test('inválido: AP-CU136-06 se muestra bajo «Cuenta a registrar» y lo escrito se conserva', async ({ page }) => {
  const d = doble({ status: 200, cuerpo: [ENTREGAS, GRUPOS] }, { status: 422, cuerpo: { codigo: 'AP-CU136-06', mensaje: 'duplicate key uq_cuenta_servicio_usuario_id', trazaId: 't-1' } })
  await abrir(page, d)
  await completar(page)
  await page.getByRole('button', { name: 'Registrar', exact: true }).click()
  const selector = page.getByLabel('Cuenta a registrar')
  await expect(selector).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByText('Esa cuenta ya está registrada.')).toBeVisible()
  await expect(page.getByLabel('Nombre')).toHaveValue('Servicio de grupos')
  await expect(page.getByText(/duplicate key/)).toHaveCount(0)
})

for (const estado of [
  { nombre: 'datos', candidatas: { status: 200, cuerpo: [ENTREGAS, GRUPOS] }, espera: /Cuenta a registrar/ },
  { nombre: 'vacio', candidatas: { status: 200, cuerpo: [] }, espera: /No hay cuentas para registrar/ },
  { nombre: 'error', candidatas: { status: 500, cuerpo: { codigo: 'AP-X', trazaId: 'traza-visual' } }, espera: /No pudimos traer las cuentas aprovisionadas/ },
] as const) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`registro ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        const d = doble(estado.candidatas)
        await abrir(page, d)
        await expect(page.getByRole('dialog').getByText(estado.espera).first()).toBeVisible()
        await page.screenshot({ path: `../../.playwright/backoffice/visual/cuentas-registro/${estado.nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled' })
        expect(d.consola.filter((t) => !/500/.test(t))).toEqual([])
      })
    }
  }
}
