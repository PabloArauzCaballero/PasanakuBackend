import { expect, test, type Page } from '@playwright/test'
import { sinViolacionesGraves } from './apoyo/accesibilidad'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * E6 (2026-12-25) · visual proof of Sistemas › Proveedores: list with operation data, record card, pending change and
 * its two dialogs, in 3 viewports × 2 themes, plus the partial state (operation endpoint down).
 * **Simulated backend, declared**: every endpoint is answered with `page.route` and SYNTHETIC data shaped like the
 * notificaciones 1.3.0 contract. It proves layout, states, keyboard and console, not the service.
 * Screenshots go to `.playwright/backoffice/visual/proveedores/` (gitignored, rule 95.7.1).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'TABLERO_SISTEMAS_VER', 'ADMIN_PLATAFORMA']
const uuid = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`

const LISTA = [
  { id: uuid(1), codigo: 'GMAIL', nombre: 'Gmail', tipo: 'CORREO', canales: 'CORREO', activo: false, prioridad: 1, saludPorcentaje: '92.00' },
  { id: uuid(2), codigo: 'FCM_PUSH', nombre: 'Firebase Cloud Messaging', tipo: 'PUSH', canales: 'PUSH', activo: true, prioridad: 1, saludPorcentaje: '100.00' },
  { id: uuid(3), codigo: 'SMS_LOCAL', nombre: 'SMS local', tipo: 'SMS', canales: 'SMS', activo: true, prioridad: 9, saludPorcentaje: '100.00' },
]
const PAGOS = [{ id: uuid(10), codigo: 'QR_SINT', nombre: 'Pasarela QR', tipo: 'PASARELA', activo: true, prioridad: 1 }]
const COSTOS = [{ proveedorId: uuid(10), costoTotal: '1840.50', moneda: 'BOB' }]
const operacion = (tablerosUrl: string | null) => ({
  metricasDisponibles: true, ventanaDeMedicionHoras: 24, consumoDesde: '2026-11-25T00:00:00Z', tablerosUrl,
  proveedores: [
    { proveedorId: uuid(1), adaptador: 'GMAIL_API', adaptadorReal: true, encendido: true, encendidoPor: 'ENTORNO', sePuedeEncender: false, latenciaP95Ms: 1240, errorPorcentaje: '8.00', envios: 1250, fallidos: 100, costos: [{ monto: '0.0000', moneda: 'BOB' }] },
    { proveedorId: uuid(2), adaptador: 'FCM', adaptadorReal: true, encendido: true, encendidoPor: 'OPERADORES', sePuedeEncender: true, latenciaP95Ms: 310, errorPorcentaje: '0.00', envios: 4830, fallidos: 0, costos: [] },
    { proveedorId: uuid(3), adaptador: 'SIMULADO', adaptadorReal: false, encendido: true, encendidoPor: 'OPERADORES', sePuedeEncender: true, envios: 25, fallidos: 0, costos: [{ monto: '5.2500', moneda: 'BOB' }] },
  ],
})
const CAMBIOS = [
  { id: uuid(90), proveedorId: uuid(3), proveedorCodigo: 'SMS_LOCAL', proveedorNombre: 'SMS local', accion: 'APAGAR', motivo: 'El operador avisó un corte programado para esta noche.', estado: 'PENDIENTE', propuestoEn: '2026-12-25T10:00:00Z', propuestoPorMi: false },
  { id: uuid(91), proveedorId: uuid(2), proveedorCodigo: 'FCM_PUSH', proveedorNombre: 'Firebase Cloud Messaging', accion: 'PRIORIDAD', prioridadAnterior: 1, prioridadNueva: 2, motivo: 'Probar primero el canal alternativo.', estado: 'PENDIENTE', propuestoEn: '2026-12-25T11:30:00Z', propuestoPorMi: true },
]
const json = (page: Page, patron: RegExp, status: number, cuerpo: unknown) =>
  page.route(patron, (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

async function abrir(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], o: { cae?: boolean } = {}) {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await json(page, /\/pagos\/proveedores$/, 200, PAGOS)
  await json(page, /\/tarifas\/costos-de-proveedor\?/, 200, COSTOS)
  await json(page, /\/notificaciones\/proveedores$/, 200, LISTA)
  await json(page, /\/notificaciones\/proveedores\/operacion$/, o.cae ? 500 : 200, o.cae ? { codigo: 'AP-X', trazaId: 'traza-visual' } : operacion('http://localhost:3310'))
  await json(page, /\/notificaciones\/proveedores\/cambios(\?.*)?$/, 200, CAMBIOS)
  await json(page, /\/sesiones\/desafios$/, 201, { desafioId: uuid(70), expiraEn: '2027-12-25T12:00:00Z', tipoDeFactor: 'TOTP' })
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema })
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, '/sistemas/proveedores')
  await expect(page.getByText('SMS local').first()).toBeVisible()
  return errores
}
const captura = (page: Page, nombre: string, viewport: (typeof VIEWPORTS)[number], tema: string) =>
  page.screenshot({ path: `../../.playwright/backoffice/visual/proveedores/${nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled', fullPage: nombre.startsWith('lista') })
const sinDesborde = async (page: Page) =>
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`lista, ficha y pedido de cambio con teclado — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema)
      await expect(page.getByText('Simulador').first()).toBeVisible()
      await expect(page.getByText('Sin medición').first()).toBeVisible()
      await sinDesborde(page)
      await captura(page, 'lista', viewport, tema)
      await sinViolacionesGraves(page, 'lista')

      const abrirFicha = page.getByRole('button', { name: /Ver la ficha de Gmail/ })
      await abrirFicha.focus()
      await page.keyboard.press('Enter')
      const cajon = page.getByRole('dialog')
      await expect(cajon.getByText('1,2 s')).toBeVisible()
      await captura(page, 'ficha', viewport, tema)
      await sinViolacionesGraves(page, 'ficha')
      await cajon.getByRole('button', { name: 'Cambiar prioridad' }).click()
      await expect(page.getByLabel('Motivo', { exact: false }).first()).toBeVisible()
      await captura(page, 'pedir', viewport, tema)
      await sinViolacionesGraves(page, 'pedir')
      expect(errores).toEqual([])
    })

    test(`aprobar y rechazar un pedido — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema)
      await page.getByRole('button', { name: 'Aprobar' }).click()
      await expect(page.getByRole('dialog')).toBeVisible()
      await captura(page, 'aprobar', viewport, tema)
      await sinViolacionesGraves(page, 'aprobar')
      await page.keyboard.press('Escape')
      await expect(page.getByRole('dialog')).toBeHidden()
      await page.getByRole('button', { name: 'Rechazar' }).click()
      await expect(page.getByLabel('Por qué no')).toBeVisible()
      await captura(page, 'rechazar', viewport, tema)
      await sinViolacionesGraves(page, 'rechazar')
      expect(errores).toEqual([])
    })
  }
}

test('parcial: sin los datos de operación la lista sigue y lo dice — escritorio × light', async ({ page }) => {
  const errores = await abrir(page, VIEWPORTS[2], 'light', { cae: true })
  await expect(page.getByText('No pudimos ver cómo están respondiendo')).toBeVisible()
  await expect(page.getByText('AP-X')).toHaveCount(0)
  await captura(page, 'lista-parcial', VIEWPORTS[2], 'light')
  expect(errores).toEqual([])
})
