import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-08 · quitar a un superusuario pide dos personas, y su suspensión urgente queda por revisar: 3 viewports × 2 temas.
 * **Backend simulado, declarado**: respuestas SINTÉTICAS con la forma de identidad.yaml. Prueba diseño, estados y consola.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const ID = '0b10c0e0-0000-4000-8000-000000000101'
const DETALLE = {
  id: ID, usuarioId: ID, codigoPublico: 'USR-001', nombres: 'Persona', apellidos: 'Sintética', correo: 'p•••@e•••.test', telefono: '+591 7•••••00',
  departamento: 'SISTEMAS', cargo: 'Administración', estado: 'SUSPENDIDO', debeCambiarContrasena: false, tieneSegundoFactor: true, roles: [],
  permisosEfectivos: [], creadoEn: '2026-11-01T10:00:00Z', revisionDeSuspension: { solicitudId: ID, sinOtroSuperusuario: true },
}
const PEDIDO = {
  id: 'sol-1', tipo: 'REVISAR', rolId: ID, codigo: 'SUPER_ADMIN', nombre: 'Superusuario', permisos: ['ACCESOS_ADMINISTRAR'], permisosDeRiesgo: [],
  motivo: 'Entró desde otro país y no responde al teléfono', propuestaPor: ID, propuestaPorNombre: 'Quien Suspendió', propuestaEn: '2026-12-26T10:00:00Z',
  venceEn: '2027-01-02T10:00:00Z', recibirian: [], afectado: { usuarioId: ID, nombre: 'Persona Sintética' }, sinOtroSuperusuario: true,
}
const SOLICITUDES = [PEDIDO, { ...PEDIDO, id: 'sol-2', tipo: 'REVOCAR', motivo: 'Dejó el área de sistemas', propuestaPorNombre: 'Quien Pide', venceEn: '2099-01-02T10:00:00Z', afectado: { usuarioId: ID, nombre: 'Persona Sintética' }, sinOtroSuperusuario: false }]
const DIR = '../../.playwright/backoffice/visual/quitar-superusuario'
const json = (page: Page, patron: RegExp, cuerpo: unknown) => page.route(patron, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`quitar y suspender a un superusuario — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => {
        if (m.type() === 'error' && !/40[0-9]|50[0-9]|Failed to load resource/.test(m.text())) errores.push(m.text())
      })
      await json(page, new RegExp(`/usuarios-internos/${ID}$`), DETALLE)
      await json(page, /\/roles(\?|$)/, [])
      await json(page, /\/roles\/solicitudes$/, SOLICITUDES)
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      await iniciarSesionDePrueba(page, ['USUARIOS_INTERNOS_GESTIONAR', 'ACCESOS_ADMINISTRAR', 'ROLES_INTERNOS_LEER', 'ROLES_INTERNOS_GESTIONAR'])

      await navegarSinRecargar(page, `/sistemas/usuarios-internos/${ID}`)
      await expect(page.getByText('La suspensión espera que otra persona la revise')).toBeVisible()
      await expect(page.getByRole('button', { name: 'Reactivar cuenta' })).toHaveCount(0)
      await page.screenshot({ path: `${DIR}/ficha.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })

      await navegarSinRecargar(page, '/sistemas/roles-internos')
      await expect(page.getByText('Se suspendió a')).toBeVisible()
      await expect(page.getByText('Lo pierde')).toBeVisible()
      await page.screenshot({ path: `${DIR}/pendientes.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      await page.getByRole('button', { name: 'No correspondía' }).click()
      await expect(page.getByRole('dialog').getByText('vuelve a estar activa, pero sin roles')).toBeVisible()
      await page.screenshot({ path: `${DIR}/devolver.${v.nombre}.${tema}.png`, animations: 'disabled' })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })
  }
}
