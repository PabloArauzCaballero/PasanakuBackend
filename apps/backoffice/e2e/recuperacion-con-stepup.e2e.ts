import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed } from './apoyo/red'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Approving an access recovery signs with step-up in two steps (`APROBAR_RECUPERACION` + id, ADR-038 §3) with the
 * e-mail factor (D39). **Simulated backend, declared** (`page.route`, SYNTHETIC data shaped like identidad.yaml 2.2.0):
 * it proves the browser flow and its requests (open on dialog → code from the e-mail → verify with CORREO → POST
 * `/aprobacion` with `{motivo, evidenciaMfa}`), not the service. Screenshots are gitignored (rule 95.7).
 */
const ID = '5e1f0000-aaaa-4bbb-8ccc-000000000001'
const SOLICITUD = { id: ID, usuarioId: 'u-1', nombres: 'Ana', apellidos: 'Prueba', alcance: 'CLAVE', estado: 'PENDIENTE', solicitadaEn: '2026-12-12T10:00:00Z', motivo: 'Perdí el teléfono' }
const EVIDENCIA = 'v2.'.padEnd(40, 'r')
const MOTIVO = 'Identidad confirmada por videollamada'
const DIR = '../../docs/trabajo/2026-12-12-l1-stepup-dinero-recuperaciones/evidencia/capturas-recuperacion'
const vence = () => new Date(Date.now() + 5 * 60_000).toISOString()
const json = (status: number, cuerpo: unknown) => ({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })

async function capturar(page: Page, nombre: string): Promise<void> {
  for (const v of [{ n: '390', w: 390, h: 844 }, { n: '768', w: 768, h: 1024 }, { n: '1440', w: 1440, h: 900 }]) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.w, height: v.h })
      await page.emulateMedia({ colorScheme: tema })
      await page.screenshot({ path: `${DIR}/${nombre}-${v.n}-${tema}.png`, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.emulateMedia({ colorScheme: 'light' })
}

test('aprobar una recuperación con el código del correo: abre el desafío atado, verifica con CORREO y manda la evidencia', async ({ page }) => {
  const red = vigilarRed(page)
  const desafios: unknown[] = []
  const verificaciones: unknown[] = []
  const aprobaciones: unknown[] = []
  await page.route(/\/cuenta\/recuperaciones(\?.*)?$/, (r) => r.fulfill(json(200, { items: aprobaciones.length ? [] : [SOLICITUD] })))
  await page.route(/\/sesiones\/desafios$/, (r) => {
    desafios.push(r.request().postDataJSON())
    return r.fulfill(json(201, { desafioId: 'd1', expiraEn: vence(), tipoDeFactor: 'CORREO' }))
  })
  await page.route(/\/sesiones\/desafios\/d1\/verificacion$/, (r) => {
    verificaciones.push(r.request().postDataJSON())
    return r.fulfill(json(200, { evidencia: EVIDENCIA, expiraEn: vence(), jti: 'j1' }))
  })
  await page.route(/\/cuenta\/recuperaciones\/[^/]+\/aprobacion$/, (r) => {
    aprobaciones.push(r.request().postDataJSON())
    return r.fulfill(json(200, { ...SOLICITUD, estado: 'APROBADA', enfriamientoHasta: vence() }))
  })

  await iniciarSesionDePrueba(page, ['SEGURIDAD_ACCESO_RESTABLECER'])
  await navegarSinRecargar(page, '/acceso/recuperaciones')
  await page.getByRole('button', { name: 'Aprobar la recuperación de Ana Prueba' }).click()

  const dialogo = page.getByRole('dialog')
  await expect(dialogo.getByTestId('origen-del-codigo')).toContainText('Te enviamos un código a tu correo')
  await expect(dialogo.getByRole('button', { name: 'Mandarme otro código' })).toBeVisible()
  expect(desafios).toEqual([{ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto: 'APROBAR_RECUPERACION', recurso: ID }])
  await dialogo.getByLabel('Motivo de la decisión').fill(MOTIVO)
  await dialogo.getByLabel('Código de 6 dígitos que te enviamos por correo').fill('481516')
  await capturar(page, 'r1-aprobar-con-correo')

  await dialogo.getByRole('button', { name: 'Aprobar recuperación' }).click()
  await expect(page.getByText('Recuperación aprobada')).toBeVisible()
  expect(desafios).toHaveLength(1)
  expect(verificaciones).toEqual([{ factor: { tipo: 'CORREO', valor: '481516' } }])
  expect(aprobaciones).toEqual([{ motivo: MOTIVO, evidenciaMfa: EVIDENCIA }])
  await afirmarRed(red, [])
})
