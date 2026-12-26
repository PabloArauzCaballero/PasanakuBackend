import { expect, test } from '@playwright/test'
import { mkdirSync, writeFileSync } from 'node:fs'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * H2.S2.M2 (recorrido-real-local) — barrido de las rutas estáticas del backoffice en 3 viewports × 2 temas.
 * **Contra el doble** `@aportaya/simulado` (Prism) y sesión de prueba con todos los permisos: NO es el backend real.
 * Registra por celda: ruta alcanzada, errores de consola y respuestas ≥400 ajenas al doble. Con `BARRIDO_DIR`
 * guarda además la captura. Sin esa variable no escribe nada.
 */
const RUTAS = ['/tablero', '/tablero/financiero', '/tablero/sistemas', '/tablero/catalogo-de-datos', '/tablero/comercial', '/operacion', '/operacion/reclamos', '/operacion/solicitudes-escaladas', '/operacion/custodia', '/operacion/cierres-diarios', '/operacion/reversos', '/operacion/retiros-pendientes', '/operacion/desembolsos', '/operacion/estado', '/cumplimiento', '/cumplimiento/verificaciones', '/cumplimiento/alertas', '/cumplimiento/casos', '/cumplimiento/uif/reportes', '/cumplimiento/uif/requerimientos', '/cumplimiento/continuidad', '/cumplimiento/actas', '/cumplimiento/riesgos/eventos', '/cumplimiento/seguridad/incidentes', '/admisiones', '/sistemas', '/sistemas/servicios', '/sistemas/despliegues', '/sistemas/base-de-datos', '/sistemas/respaldos', '/sistemas/proveedores', '/sistemas/outbox', '/sistemas/webhooks', '/sistemas/accesos', '/sistemas/incidentes', '/sistemas/usuarios-internos', '/sistemas/roles-internos', '/sistemas/permisos-internos', '/sistemas/operaciones', '/sistemas/flujos', '/sistemas/bitacora', '/sistemas/catalogos-operativos', '/contabilidad', '/contabilidad/presupuesto', '/contabilidad/compras', '/contabilidad/cobros', '/ayuda', '/publicidad', '/publicidad/anunciantes', '/publicidad/campanas', '/publicidad/moderacion', '/publicidad/desempeno', '/publicidad/liquidacion', '/configuracion', '/configuracion/tarifario', '/configuracion/mensajeria', '/configuracion/reportes', '/contabilidad/estados']
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'ALERTAS_RIESGO_LEER', 'ADMIN_PLATAFORMA', 'AUDITORIA_LEER', 'BILLETERA_VER_TERCEROS', 'BLOQUEO_AUTORIDAD_LEVANTAR', 'BLOQUEO_AUTORIDAD_REGISTRAR', 'CATALOGO_DATOS_EDITAR', 'CATALOGO_EDITAR', 'CONTABILIDAD_ERP_ACTIVOS_FIJOS', 'CONTABILIDAD_ERP_CERRAR', 'CONTABILIDAD_ERP_COBRAR', 'CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR', 'CONTABILIDAD_ERP_PRESUPUESTO', 'CONTABILIDAD_ERP_REPORTES', 'CONVERSACIONES_MODERAR', 'DATOS_SENSIBLES_LEER', 'INCUMPLIMIENTO_RESOLVER', 'PARTICIPANTES_APELACION_RESOLVER', 'PARTICIPANTES_LEER', 'PERMISOS_INTERNOS_LEER', 'PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_MODERAR', 'RECARGA_VER', 'RECLAMO_VER', 'ROLES_INTERNOS_LEER', 'SEGURIDAD_ACCESO_RESTABLECER', 'SOLICITUD_INGRESO_RESOLVER', 'SOLICITUD_INGRESO_VER', 'TABLERO_COMERCIAL_VER', 'TABLERO_FINANCIERO_VER', 'TABLERO_SISTEMAS_VER', 'TARIFARIO_ADMINISTRAR', 'USUARIOS_INTERNOS_GESTIONAR', 'USUARIOS_INTERNOS_LEER', 'VERIFICACION_RESOLVER', 'ver:admisiones', 'ver:ayuda', 'ver:catalogo', 'ver:configuracion', 'ver:contabilidad', 'ver:cumplimiento', 'ver:grupos', 'ver:operacion', 'ver:postulaciones', 'ver:publicidad', 'ver:sistemas', 'ver:tablero', 'CONTABILIDAD_ERP_ESTADOS_GENERAR']
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const

const SALIDA = process.env.BARRIDO_DIR
const filas: unknown[] = []

test.describe('Barrido del backoffice (3 viewports × 2 temas, contra el doble)', () => {
  for (const vp of VIEWPORTS) {
    for (const tema of ['claro', 'oscuro'] as const) {
      test(`${vp.nombre} · ${tema}`, async ({ page }) => {
        test.setTimeout(600_000)
        await page.setViewportSize({ width: vp.width, height: vp.height })
        await page.emulateMedia({ colorScheme: tema === 'oscuro' ? 'dark' : 'light', reducedMotion: 'reduce' })
        const consola: string[] = []
        const red: string[] = []
        page.on('console', (m) => { if (m.type() === 'error') consola.push(m.text().slice(0, 160)) })
        page.on('response', (r) => { if (r.status() >= 400) red.push(`${r.status()} ${new URL(r.url()).pathname}`) })
        await iniciarSesionDePrueba(page, PERMISOS)
        // Cada `goto` recarga la app y la sesión se restaura por el refresco: el doble lo responde con los mismos permisos.
        const acceso = `e2e.${Buffer.from(JSON.stringify({ permisos: PERMISOS, rol: 'oficial', sub: 'e2e' })).toString('base64url')}.firma`
        await page.route('**/sesion/refrescar', (route) => route.fulfill({ status: 200, json: { acceso, permisos: PERMISOS, rol: 'oficial' } }))
        if (SALIDA) mkdirSync(SALIDA, { recursive: true })
        for (const ruta of RUTAS) {
          consola.length = 0
          red.length = 0
          await page.goto(ruta)
          await page.locator('#contenido').waitFor({ state: 'visible', timeout: 15_000 }).catch(() => undefined)
          await page.waitForLoadState('networkidle').catch(() => undefined)
          const desbordaX = await page.evaluate(() => document.documentElement.scrollWidth > document.documentElement.clientWidth + 1)
          filas.push({ ruta, viewport: vp.nombre, tema, llego: new URL(page.url()).pathname, consola: [...consola], red: [...red], desbordaX })
          if (SALIDA) await page.screenshot({ path: `${SALIDA}/${vp.nombre}-${tema}-${ruta.replace(/\//g, '_')}.png` })
        }
        // El desborde horizontal de página es un defecto (hallazgo de /ayuda: los segmentos del filtro lo provocaban).
        const desbordan = (filas as { ruta: string; viewport: string; tema: string; desbordaX: boolean }[]).filter((f) => f.viewport === vp.nombre && f.tema === tema && f.desbordaX).map((f) => f.ruta)
        expect(desbordan).toEqual([])
      })
    }
  }
  test.afterAll(() => {
    if (SALIDA) writeFileSync(`${SALIDA}/matriz.json`, JSON.stringify(filas, null, 1))
  })
})
