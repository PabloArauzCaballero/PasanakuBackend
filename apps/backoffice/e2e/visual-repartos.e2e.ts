import { expect, test, type Page } from '@playwright/test'
import { readFileSync } from 'node:fs'
import path from 'node:path'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-215 · «Pagos al terminar un grupo» con los permisos del cargo real de Tesorería, tomados del catálogo versionado. Las
 * respuestas son un DOBLE con la forma del contrato y datos sintéticos: prueba la pantalla, no el servicio.
 */
const SEMILLA = readFileSync(path.resolve(__dirname, '../../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8')
const CONCEDIDOS = new Map<string, string[]>()
for (const m of SEMILLA.matchAll(/FROM rol WHERE codigo = '([A-Z_]+)'\)\s*,\s*\(SELECT id FROM permiso WHERE codigo = '([A-Z_]+)'\)/g)) {
  CONCEDIDOS.set(m[1]!, [...(CONCEDIDOS.get(m[1]!) ?? []), m[2]!])
}
const entrarComo = (page: Page, rol: string) => iniciarSesionDePrueba(page, [rol, ...(CONCEDIDOS.get(rol) ?? [])], rol)

const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 780 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const id = (n: number) => `21500000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const bs = (monto: string) => ({ monto, moneda: 'BOB' })
const PAGOS = {
  items: [
    { repartoId: id(1), grupoId: id(11), usuarioId: id(21), tipo: 'COMPLETA_BOLSA', estado: 'PENDIENTE', motivoDeEspera: 'SIN_PLATA_EN_EL_GRUPO', monto: bs('1250.00'), creadoEn: '2026-12-20T14:00:00Z' },
    { repartoId: id(2), grupoId: id(12), usuarioId: id(22), tipo: 'DEVOLUCION', estado: 'PENDIENTE', motivoDeEspera: 'SIN_BILLETERA', monto: bs('300.00'), creadoEn: '2026-12-21T14:00:00Z' },
  ],
}
const CIERRES = {
  items: [
    { cierreId: id(31), grupoId: id(13), motivo: 'FALTA_EL_ASIENTO_DE_UNA_ENTREGA', recibidoEn: '2026-12-22T14:00:00Z' },
    { cierreId: id(32), grupoId: id(14), motivo: 'QUEDA_PLATA_SIN_DUENO', queda: bs('12.50'), recibidoEn: '2026-12-23T14:00:00Z' },
  ],
}
const VACIO = { items: [] }
const FALLA = { codigo: 'AP-GW-500', mensaje: 'crudo', trazaId: 'traza-visual' }
const VISTAS = [
  { nombre: 'datos', status: 200, pagos: PAGOS, cierres: CIERRES, espera: ['Completa la bolsa', 'Quedó plata sin dueño', 'Todavía no se sabe'] },
  { nombre: 'vacio', status: 200, pagos: VACIO, cierres: VACIO, espera: ['No hay pagos esperando.', 'No hay grupos por revisar.'] },
  { nombre: 'error', status: 500, pagos: FALLA, cierres: FALLA, espera: ['Volver a intentar'] },
  { nombre: 'cargando', status: 0, pagos: VACIO, cierres: VACIO, espera: ['Grupos por revisar'] },
] as const

/** `status: 0` deja el pedido sin contestar: la pantalla se queda cargando. */
async function servir(page: Page, ruta: RegExp, status: number, cuerpo: unknown): Promise<void> {
  await page.route(ruta, (r) => (status === 0 ? undefined : r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })))
}

for (const vista of VISTAS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`Tesorería: ${vista.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
        await servir(page, /\/contabilidad\/repartos(\?|$)/, vista.status, vista.pagos)
        await servir(page, /\/contabilidad\/cierres-de-grupos(\?|$)/, vista.status, vista.cierres)
        await entrarComo(page, 'TESORERIA')
        await navegarSinRecargar(page, '/operacion/repartos')
        await expect(page.getByRole('heading', { level: 1, name: 'Pagos al terminar un grupo' })).toBeVisible()
        for (const texto of vista.espera) await expect(page.getByText(texto).locator('visible=true').first()).toBeVisible()
        await expect(page.getByText('crudo')).toHaveCount(0)
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'sin desborde').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/repartos/${vista.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}

test('solo Tesorería y la gerencia de finanzas tienen el permiso', () => {
  const quienes = [...CONCEDIDOS].filter(([, permisos]) => permisos.includes('TESORERIA_OPERAR')).map(([rol]) => rol)
  expect(quienes.sort()).toEqual(['FINANCE_MANAGER', 'TESORERIA'])
})

for (const rol of ['CONTABILIDAD', 'AUDITOR_INTERNO', 'SOPORTE', 'ADMIN_PLATAFORMA']) {
  test(`${rol} no entra ni la pide al servidor`, async ({ page }) => {
    const pedidos: string[] = []
    page.on('request', (r) => /\/contabilidad\/(repartos|cierres-de-grupos)/.test(r.url()) && pedidos.push(r.url()))
    await entrarComo(page, rol)
    await navegarSinRecargar(page, '/operacion/repartos')
    await expect(page).not.toHaveURL(/operacion\/repartos/)
    await expect(page.getByRole('link', { name: 'Pagos al terminar un grupo' })).toHaveCount(0)
    expect(pedidos).toEqual([])
  })
}
