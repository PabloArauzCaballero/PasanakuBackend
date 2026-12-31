import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-68, CU-99 y CU-123 · prueba visual de lo que espera a una segunda persona. Servidor simulado y datos sintéticos, declarados. */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const ID = (n: number) => `0b10c0e0-0000-4000-8000-00000000f0${String(n).padStart(2, '0')}`
const PROVEEDORES = [
  { proveedorId: ID(1), codigo: 'PASARELA_SINTETICA', nombre: 'Pasarela sintética', tipo: 'PASARELA', urlBase: 'https://pagos.pasarela-sintetica.example/api/v2/cobros', comisionFija: '0.50', comisionPorcentual: '1.250', soportaWebhook: true, soportaConsultaEstado: true, prioridad: 5, solicitadoPor: ID(20), solicitadoEn: '2026-12-21T15:00:00Z', motivo: 'Hace falta otra pasarela para cuando la principal no contesta.' },
]
const CORRIDAS = [
  { corridaId: ID(2), operacion: 'DEVENGAR', fecha: '2026-12-20', alcance: 12, solicitadaPor: ID(20), solicitadaEn: '2026-12-21T16:00:00Z', motivo: 'El reloj no corrió el domingo.' },
  { corridaId: ID(3), operacion: 'REINTENTAR_INSTRUCCIONES', alcance: 1, solicitadaPor: ID(21), solicitadaEn: '2026-12-22T09:00:00Z', motivo: 'Quedó un movimiento sin registrar después del corte.', impedimento: 'LA_PEDISTE' },
]
const CAMBIOS = [
  { pedidoId: ID(4), grupoId: ID(5), grupoNombre: 'Pasanaku sintético del barrio', salienteUsuarioId: ID(6), entranteUsuarioId: ID(7), solicitadaPor: ID(20), solicitadaEn: '2026-12-21T18:00:00Z', motivo: 'No responde al grupo desde hace un mes.' },
]
const RUTAS = { proveedores: /\/pagos\/proveedores\/pendientes/, corridas: /\/inversiones\/corridas\/pendientes/, cambios: /\/grupos\/administrador\/sustituciones-pendientes/ }
const PERMISOS = ['ver:operacion', 'PROVEEDOR_PAGO_REGISTRAR', 'INVERSIONES_PROCESAR', 'GRUPO_ADMINISTRADOR_SUSTITUIR', 'AUDITORIA_LEER']
const lista = (page: Page, patron: RegExp, items: unknown[]) => page.route(patron, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items }) }))

for (const viewport of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`esperan una segunda persona — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await lista(page, RUTAS.proveedores, PROVEEDORES)
      await lista(page, RUTAS.corridas, CORRIDAS)
      await lista(page, RUTAS.cambios, CAMBIOS)
      // Sin esto lo contesta el simulado que esté levantado; uno viejo no tiene la ruta.
      await page.route('**/sesion/correo', (r) => r.fulfill({ json: { confirmado: true } }))
      await iniciarSesionDePrueba(page, PERMISOS)
      await navegarSinRecargar(page, '/operacion/por-autorizar')
      const captura = (nombre: string) => page.screenshot({ path: `../../.playwright/backoffice/visual/segunda-persona/${nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled', fullPage: true })

      await expect(page.getByRole('heading', { name: 'Pasanaku sintético del barrio' })).toBeVisible()
      await expect(page.getByText('La pediste vos: la firma otra persona.')).toBeVisible()
      await expect(page.getByRole('button', { name: 'Retirar mi pedido' })).toBeVisible()
      await captura('datos')
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)

      const cambio = page.locator('ap-tarjeta-de-pendiente').filter({ hasText: 'Pasanaku sintético del barrio' })
      await cambio.getByRole('button', { name: 'Rechazar' }).click()
      await expect(page.getByRole('dialog').getByText('El grupo sigue con el mismo administrador.')).toBeVisible()
      await captura('rechazo')
      expect(errores).toEqual([])
    })

    test(`esperan una segunda persona, vacío y con error — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await lista(page, RUTAS.proveedores, [])
      await page.route(RUTAS.corridas, (r) => r.fulfill({ status: 503, contentType: 'application/json', body: '{}' }))
      await page.route(RUTAS.cambios, () => undefined) // Nunca contesta: queda cargando.
      await iniciarSesionDePrueba(page, PERMISOS)
      await navegarSinRecargar(page, '/operacion/por-autorizar')
      await expect(page.getByText('No hay proveedores esperando.')).toBeVisible()
      await expect(page.getByText('No pudimos cargar los trabajos de inversiones.')).toBeVisible()
      await page.screenshot({ path: `../../.playwright/backoffice/visual/segunda-persona/estados-${viewport.nombre}-${tema}.png`, animations: 'disabled', fullPage: true })
    })
  }
}
