import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { permisosDeCargo } from './apoyo/cargos'

/**
 * D7 · prueba visual de Operación › Solicitudes escaladas en 3 viewports × 2 temas, con sus estados y las dos personas
 * que la abren: quien entra a Admisiones y quien solo puede verla. **Backend simulado, declarado**: `page.route` con
 * datos SINTÉTICOS de la forma de `SolicitudDeAdmision` (grupos.yaml). No prueba el servicio.
 * Capturas en `.playwright/backoffice/visual/escaladas/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const fila = (n: number, postulante: string, dia: string) => ({
  solicitudId: `aaaaaaaa-0000-4000-8000-00000000000${n}`, usuarioId: `bbbbbbbb-0000-4000-8000-00000000000${n}`, postulante,
  grupoId: 'cccccccc-0000-4000-8000-000000000001', grupoCodigo: 'PSK-0042', cuposSolicitados: n, mensaje: null, puntaje: '0.82', porEnlace: false,
  estado: 'PENDIENTE', fechaSolicitud: `2026-12-${dia}T12:00:00Z`, escaladaEn: '2026-12-22T12:00:00Z',
})
const FILAS = [fila(1, 'Persona de prueba A', '18'), fila(2, 'Persona de prueba B', '20')]
// Soporte las ve; resolverlas (`SOLICITUD_INGRESO_RESOLVER`) es del gerente de operaciones.
const SOLO_VER = permisosDeCargo('SOPORTE')
const CON_ADMISIONES = permisosDeCargo('OPERATIONS_MANAGER')

const CASOS = [
  { nombre: 'datos', permisos: CON_ADMISIONES, status: 200, cuerpo: FILAS, espera: /Persona de prueba A/, enlaces: true },
  { nombre: 'solo-ver', permisos: SOLO_VER, status: 200, cuerpo: FILAS, espera: /es de quien tiene acceso a Admisiones/, enlaces: false },
  { nombre: 'solo-codigo-admin', permisos: ['SOLICITUD_INGRESO_VER', 'ADMIN_PLATAFORMA'], status: 200, cuerpo: FILAS, espera: /es de quien tiene acceso a Admisiones/, enlaces: false },
  { nombre: 'vacio', permisos: CON_ADMISIONES, status: 200, cuerpo: [], espera: /No hay solicitudes escaladas/, enlaces: false },
  { nombre: 'error', permisos: CON_ADMISIONES, status: 500, cuerpo: { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-visual' }, espera: /Volver a intentar/, enlaces: false },
] as const

async function abrir(page: Page, caso: (typeof CASOS)[number], errores: string[]): Promise<void> {
  page.on('console', (m) => {
    if (m.type() === 'error' && !(caso.status === 500 && /500/.test(m.text()))) errores.push(m.text())
  })
  await page.route(/\/grupos\/solicitudes-escaladas$/, (r) => r.fulfill({ status: caso.status, contentType: 'application/json', body: JSON.stringify(caso.cuerpo) }))
  await iniciarSesionDePrueba(page, [...caso.permisos])
  await navegarSinRecargar(page, '/operacion/solicitudes-escaladas')
}

for (const caso of CASOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`solicitudes escaladas ${caso.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
        await abrir(page, caso, errores)
        await expect(page.getByRole('heading', { level: 1, name: /Solicitudes de ingreso escaladas/ })).toBeVisible()
        await expect(page.getByText(caso.espera).first()).toBeVisible()
        await expect(page.getByText('crudo del backend')).toHaveCount(0)
        await expect(page.locator('main a[href^="/admisiones/"]')).toHaveCount(caso.enlaces ? FILAS.length : 0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/escaladas/${caso.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
