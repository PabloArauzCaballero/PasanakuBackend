import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * E13 H1.S2.M5 · prueba visual del conflicto de segregación antes de enviar, del pedido de excepción y de la bandeja de
 * excepciones, en 3 viewports × 2 temas. **Backend simulado, declarado**, con datos sintéticos.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const PERMISOS = ['USUARIOS_INTERNOS_GESTIONAR', 'ACCESOS_ADMINISTRAR', 'SEGREGACION_EXCEPCION_APROBAR', 'RESPONSABLE_SEGURIDAD', 'SEGURIDAD_ACCESO_RESTABLECER']

const usuario = (n: number, extra: Record<string, unknown> = {}) => ({
  id: `0b10c0e0-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`, usuarioId: `0b10c0e0-0000-4000-8000-0000000001${String(n).padStart(2, '0')}`,
  codigoPublico: `USR-00${n}`, nombres: `Persona${n}`, apellidos: 'Sintética', correo: `persona${n}@ejemplo.test`, telefono: '+59170000000',
  departamento: 'OPERACIONES', cargo: 'Analista', estado: 'ACTIVO', debeCambiarContrasena: false, tieneSegundoFactor: true, roles: ['SOPORTE'],
  creadoEn: `2026-11-0${n}T10:00:00Z`, ...extra,
})
const USUARIOS = [usuario(1), usuario(2, { estado: 'SUSPENDIDO', roles: [] }), usuario(3, { motivoBloqueo: 'ORDEN_ADMIN', bloqueadoHasta: null }), usuario(4, { estado: 'BAJA_LABORAL', roles: [], tieneSegundoFactor: false })]
const fila = (n: number, extra: Record<string, unknown> = {}) => ({
  asignacionId: `0b10c0e0-0000-4000-8000-0000000002${String(n).padStart(2, '0')}`, usuarioId: `0b10c0e0-0000-4000-8000-0000000001${String(n).padStart(2, '0')}`,
  nombre: `Persona${n} Sintética`, estadoCuenta: 'ACTIVO', rolCodigo: 'SOPORTE', ambito: 'GLOBAL', otorgadaPor: '0b10c0e0-0000-4000-8000-000000000999', otorgadaEn: '2026-11-01T10:00:00Z', vigenteHasta: null, totpConfirmado: true, ...extra,
})
const INFORME = { seccion: 'VIVOS', generadoEn: '2026-11-25T12:00:00Z', items: [fila(1), fila(2, { vigenteHasta: '2026-12-01T00:00:00Z' }), fila(3, { totpConfirmado: false })], pagina: 1, limite: 25, total: 3, totalPaginas: 1 }

const json = (page: Page, patron: RegExp, status: number, cuerpo: unknown) => page.route(patron, (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))
const LISTA = /\/usuarios-internos(\?|$)/

const ROL = { id: '0b10c0e0-0000-4000-8000-000000000301', codigo: 'TESORERIA', nombre: 'Tesorería', departamento: 'FINANZAS', permisos: ['ENTREGA_EJECUTAR'] }
const CONFLICTO = { admiteExcepcion: true, pares: [{ permisoUno: 'REVERSO_AUTORIZAR', permisoOtro: 'ENTREGA_EJECUTAR', admiteExcepcion: true }] }
const EXCEPCIONES = [
  { id: '0b10c0e0-0000-4000-8000-000000000401', usuarioId: USUARIOS[0]!.usuarioId, rolId: ROL.id, rolCodigo: 'TESORERIA', usuarioNombre: 'Persona1 Sintética', pedidaPorNombre: 'Persona2 Sintética', estado: 'PENDIENTE', motivo: 'Cubre una ausencia sintética de dos días.', pedidaPor: USUARIOS[1]!.usuarioId, pedidaEn: '2026-12-29T10:00:00Z', venceEn: '2026-12-31T10:00:00Z' },
]

async function preparar(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], ruta: string): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema })
  await json(page, /\/usuarios-internos(\?|$)/, 200, USUARIOS)
  await json(page, /\/roles(\?|$)/, 200, [ROL])
  await json(page, /\/roles\/excepciones(\?|$)/, 200, EXCEPCIONES)
  await json(page, /\/roles\/excepciones\/conflicto/, 200, CONFLICTO)
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, ruta)
  return errores
}

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    const foto = (page: Page, nombre: string) => page.screenshot({ path: `../../.playwright/backoffice/visual/segregacion/${nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled' })

    test(`conflicto antes de enviar y pedido de excepción — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, viewport, tema, '/sistemas/usuarios-internos')
      await expect(page.getByText(/Persona1 Sintética/).first()).toBeVisible()
      const directo = page.getByRole('button', { name: /Asignar (un )?rol(es)? a Persona1/ })
      if (!(await directo.first().isVisible())) {
        const mas = page.locator('summary[aria-label^="Más acciones para Persona1"]')
        await mas.scrollIntoViewIfNeeded()
        await mas.click()
      }
      await directo.first().click()
      const dialogo = page.getByRole('dialog')
      await dialogo.getByLabel('Rol', { exact: true }).selectOption({ label: 'Tesorería (FINANZAS)' })
      await expect(dialogo.getByText('Este rol choca con lo que la persona ya puede hacer')).toBeVisible()
      await expect(dialogo.getByRole('button', { name: 'Asignar rol' })).toBeDisabled()
      await foto(page, 'conflicto')
      await dialogo.getByRole('button', { name: 'Pedir excepción temporal' }).click()
      await expect(page.getByRole('dialog').getByRole('heading')).toContainText(/excepción/i)
      await foto(page, 'pedido')
      expect(errores).toEqual([])
    })

    test(`bandeja de excepciones — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, viewport, tema, '/sistemas/excepciones-de-segregacion')
      await expect(page.getByText('PENDIENTE', { exact: true })).toBeVisible()
      await foto(page, 'bandeja')
      expect(errores).toEqual([])
    })
  }
}
