import { expect, test, type Page, type Request } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Two-step step-up with the e-mail factor (D39 in TEST): creating an internal user. **Simulated backend, declared**:
 * identity answers through `page.route` with SYNTHETIC data shaped like identidad.yaml 2.2.0 (`tipoDeFactor`). It proves
 * the browser flow and its requests (open → code from the e-mail → verify with CORREO → POST with the evidence), not the
 * service. Screenshots in `.playwright/backoffice/visual/stepup-por-correo/` (gitignored).
 */
const PERMISOS = ['USUARIOS_INTERNOS_GESTIONAR', 'ACCESOS_ADMINISTRAR']
const ROLES = [{ id: 'r1', codigo: 'AUDITOR', nombre: 'Auditor', ambito: 'INTERNO', departamento: 'AUDITORIA', descripcion: null, esSistema: true, permisos: [] }]
const EVIDENCIA = 'e'.repeat(40)
const DIR = '../../.playwright/backoffice/visual/stepup-por-correo'
const json = (page: Page, patron: RegExp, status: number, cuerpo: unknown) => page.route(patron, (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

for (const tema of ['light', 'dark'] as const) {
  test(`alta de usuario interno con el código del correo — escritorio × ${tema}`, async ({ page }) => {
    const errores: string[] = []
    page.on('console', (m) => {
      if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
    })
    const vence = () => new Date(Date.now() + 5 * 60_000).toISOString()
    let desafios = 0
    const verificaciones: Request[] = []
    const altas: Request[] = []
    await json(page, /\/usuarios-internos(\?|$)/, 200, [])
    await json(page, /\/roles\?asignablesAPersonalInterno/, 200, ROLES)
    await page.route(/\/sesiones\/desafios$/, (r) => {
      desafios++
      return r.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify({ desafioId: `d${desafios}`, expiraEn: vence(), tipoDeFactor: 'CORREO' }) })
    })
    await page.route(/\/sesiones\/desafios\/[^/]+\/verificacion$/, (r) => {
      verificaciones.push(r.request())
      return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ evidencia: EVIDENCIA, expiraEn: vence(), jti: 'j1' }) })
    })
    await page.route(/\/usuarios-internos$/, (r) => {
      if (r.request().method() !== 'POST') return r.fallback()
      altas.push(r.request())
      return r.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify({ id: 'u1', usuarioId: 'u1', codigoPublico: 'USR-001' }) })
    })

    await page.setViewportSize({ width: 1440, height: 900 })
    await page.emulateMedia({ colorScheme: tema })
    await iniciarSesionDePrueba(page, PERMISOS)
    await navegarSinRecargar(page, '/sistemas/usuarios-internos')
    await page.getByRole('button', { name: /Nuevo usuario interno/ }).first().click()

    const dialogo = page.getByRole('dialog')
    await expect(dialogo.getByTestId('origen-del-codigo')).toContainText('Te enviamos un código a tu correo')
    await expect(dialogo.getByText('Mandarme otro código')).toBeVisible()
    await expect(dialogo).not.toContainText('aplicación de autenticación')
    expect(desafios).toBe(1)

    await dialogo.getByLabel(/^Nombres/).fill('Ana')
    await dialogo.getByLabel(/^Apellidos/).fill('Prueba')
    await dialogo.getByLabel(/^Correo institucional/).fill('ana.prueba@ejemplo.test')
    await dialogo.getByLabel(/^Teléfono móvil/).fill('+59170000001')
    await dialogo.getByLabel(/^Fecha de nacimiento/).fill('1988-03-21')
    await dialogo.getByLabel(/^Cargo/).fill('Analista')
    await dialogo.getByLabel(/^Por qué se da de alta/).fill('Ingreso aprobado por RRHH')
    await dialogo.locator('ap-campo-otp input').first().pressSequentially('481516')
    await page.screenshot({ path: `${DIR}/dialogo-${tema}.png`, animations: 'disabled' })

    await dialogo.getByRole('button', { name: 'Crear usuario' }).click()
    await expect(dialogo).toBeHidden()
    expect(desafios).toBe(1)
    expect(verificaciones).toHaveLength(1)
    expect(verificaciones[0].url()).toMatch(/\/sesiones\/desafios\/d1\/verificacion$/)
    expect(verificaciones[0].postDataJSON()).toEqual({ factor: { tipo: 'CORREO', valor: '481516' } })
    expect(altas).toHaveLength(1)
    expect(JSON.stringify(altas[0].postDataJSON())).toContain(EVIDENCIA)
    expect(errores).toEqual([])
  })
}
