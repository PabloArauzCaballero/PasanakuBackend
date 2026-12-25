import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { PAQUETE, SOCIO, estadoInicial, instalarDoble, vigilarRed } from './doble-del-alta'

/**
 * E7 — Prueba visual del alta de un negocio: bandeja, los siete pasos del asistente, el conflicto de dos personas
 * editando, los paquetes y su formulario, la importación con errores de celda y la bandeja en error, en 3 viewports
 * (360×800, 768×1024, 1280×800) × 2 temas, con movimiento reducido. **Backend simulado** (`doble-del-alta.ts`). Capturas
 * en `.playwright/backoffice/visual/socios/` (gitignored; artifact de CI). Cada captura exige consola sin errores y que
 * la página no se desborde a lo ancho.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 800 },
  { nombre: 'tablet', width: 768, height: 1024 },
  { nombre: 'escritorio', width: 1280, height: 800 },
] as const
const TEMAS = ['light', 'dark'] as const
const DIR = '../../.playwright/backoffice/visual/socios'
const CSV = { name: 'catalogo.csv', mimeType: 'text/csv', buffer: Buffer.from('titulo,precio\nPan integral,12.50') }

async function preparar(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  return errores
}

async function foto(page: Page, nombre: string, v: (typeof VIEWPORTS)[number], tema: string): Promise<void> {
  // Si se desborda, dice QUÉ elemento: sin eso hay que buscarlo a mano.
  const desborde = await page.evaluate(() => {
    const raiz = document.documentElement
    if (raiz.scrollWidth <= raiz.clientWidth) return []
    return [...document.querySelectorAll('*')].filter((e) => e.getBoundingClientRect().right > raiz.clientWidth + 1).slice(0, 5).map((e) => `${e.tagName.toLowerCase()}.${e.className}`)
  })
  expect(desborde, `${nombre}: la página no se desborda a lo ancho`).toEqual([])
  await page.evaluate(() => window.scrollTo(0, 0)) // la barra fija sale arriba y no en el medio de la captura
  await page.screenshot({ path: `${DIR}/${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
}

for (const v of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`socios visual — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      const estado = estadoInicial()
      estado.documentos.push({ documentoId: '00000000-0000-4000-8000-000000000001', tipo: 'NIT', tipoContenido: 'application/pdf', tamanoBytes: 184_320, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-02T12:00:00Z', reservado: false }, { documentoId: '00000000-0000-4000-8000-000000000009', tipo: 'OTRO', tipoContenido: 'image/png', tamanoBytes: 90_000, huellaSha256: 'c'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-02T12:00:00Z', reservado: true })
      estado.representante = { usuarioId: 'u', nombre: 'Ana P.', kycAprobado: true }
      estado.beneficiarios = [{ beneficiarioId: 'b-1', nombre: 'Dueña Sintética', documentoEnmascarado: '***321', criterio: 'PARTICIPACION', porcentaje: '60.00', expuestoPoliticamente: true, resultadoCribado: 'COINCIDENCIA_POTENCIAL' }]
      estado.cuenta = { instrumentoId: 'i', entidadFinanciera: 'Banco Sintético', enmascarado: '****4321', titularNombre: 'Panadería Sintética SRL', moneda: 'BOB', estadoVerificacion: 'PENDIENTE', bloqueadoHasta: '2026-12-08T12:00:00Z' }
      await instalarDoble(page, {}, estado)
      await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])

      await navegarSinRecargar(page, '/publicidad/socios')
      await expect(page.getByText('Ferretería Ficticia SA').first()).toBeVisible()
      await expect(page.getByText('Hay 1 negocio aprobado sin nadie')).toBeVisible()
      await foto(page, 'bandeja', v, tema)
      await page.getByRole('button', { name: 'Ver esos negocios' }).click()
      await expect(page.getByText('Librería Inventada SRL').first()).toBeVisible()
      await foto(page, 'bandeja-sin-administrador', v, tema)

      await navegarSinRecargar(page, '/publicidad/socios/nuevo')
      await page.getByRole('button', { name: 'Guardar y seguir' }).click()
      await expect(page.getByLabel('NIT', { exact: true })).toHaveAttribute('aria-invalid', 'true')
      await foto(page, 'nuevo-con-errores', v, tema)

      const abrir = async (paso: string, visible: string | RegExp, nombre = `paso-${paso}`): Promise<void> => {
        await navegarSinRecargar(page, '/publicidad/socios')
        await navegarSinRecargar(page, `/publicidad/socios/${SOCIO}?paso=${paso}`)
        await expect(page.getByRole('heading', { level: 1, name: 'Panadería Sintética SRL' })).toBeVisible()
        await expect(page.getByRole('region').getByText(visible).first()).toBeVisible()
        await foto(page, nombre, v, tema)
      }
      await abrir('datos', 'Domicilio legal')
      await abrir('documentos', 'Vigente')
      await abrir('personas', 'Dueña Sintética')
      await page.getByRole('button', { name: 'Cambiar la declaración' }).click()
      await foto(page, 'paso-personas-editando', v, tema)
      await abrir('cuenta', 'Pendiente de verificación')
      await expect(page.getByText('Listas simuladas: no sirve como control real')).toBeVisible()
      await abrir('decision', /Todavía faltan datos o documentos/)
      const confirmada = { cribadoId: 'c-9', sobre: 'BENEFICIARIO', nombre: 'Dueña Anterior Sintética', estado: 'CONFIRMADA', vigente: false, hechaEn: '2026-12-02T12:00:00Z', resueltaEn: '2026-12-03T12:00:00Z' }
      estado.coincidencias = [confirmada]
      await abrir('decision', 'Negocio frenado por Cumplimiento', 'paso-decision-frenado')
      estado.coincidencias = [{ ...confirmada, estado: 'LIBERADA', liberadaEn: '2026-12-04T12:00:00Z' }]
      await abrir('decision', 'Confirmada y liberada', 'paso-decision-liberado')
      await abrir('paquete', /cuando el expediente está aprobado/, 'paso-paquete-bloqueado')
      for (const tipo of ['MATRICULA_SEPREC', 'PODER_REPRESENTANTE']) estado.documentos.push({ ...estado.documentos[0]!, documentoId: tipo, tipo })
      Object.assign(estado, { estado: 'APROBADO', cribado: { cribadoId: 'c', resultado: 'SIN_COINCIDENCIA' }, beneficiarios: estado.beneficiarios.map((b) => ({ ...b, resultadoCribado: 'DESCARTADA' })), cuenta: { ...estado.cuenta, estadoVerificacion: 'VERIFICADO' } })
      await abrir('paquete', 'Sintético de prueba')
      estado.paquete = { paqueteId: PAQUETE.paqueteId, codigo: PAQUETE.codigo, nombre: PAQUETE.nombre }
      estado.sinRol = [{ representanteId: 'r-9', nombre: 'Rosa M.', correoEnmascarado: 'r***@e***.invalid', desde: '2026-10-05T12:00:00Z', version: 1 }]
      await abrir('accesos', 'Rosa M.', 'paso-accesos-sin-rol')
      await page.getByRole('button', { name: 'Dar acceso' }).click()
      await expect(page.getByText('Elegí qué rol le corresponde.')).toBeVisible()
      await page.getByLabel('Rol de Rosa M.').selectOption('ADMIN')
      await page.getByRole('button', { name: 'Dar acceso' }).click()
      await expect(page.getByText('Rosa M. ya tiene rol. Le mandamos el enlace')).toBeVisible()
      await foto(page, 'paso-accesos-rol-dado', v, tema)
      estado.usuarios = [
        { representanteId: 'r-1', usuarioId: 'u-1', nombre: 'Bruno S.', correoEnmascarado: 'b***@e***.invalid', rol: 'ADMIN', plantilla: 'ADMIN', permisos: [], todasLasSucursales: true, sucursales: [], version: 1, estado: 'ACTIVO', acceso: { estado: 'ACTIVO' }, creadoEn: '2026-12-05T12:00:00Z' },
        { representanteId: 'r-2', usuarioId: 'u-2', nombre: 'Carla S.', correoEnmascarado: 'c***@e***.invalid', rol: 'A_MEDIDA', plantilla: 'A_MEDIDA', permisos: ['VENTAS_VER'], todasLasSucursales: true, sucursales: [], version: 1, estado: 'ACTIVO', acceso: { estado: 'INVITACION_VENCIDA', invitacionVenceEn: '2026-12-01T12:00:00Z' }, creadoEn: '2026-12-05T12:00:00Z' },
      ]
      await abrir('accesos', 'Carla S.')

      await navegarSinRecargar(page, '/publicidad/socios/paquetes')
      await expect(page.getByText('Sintético de prueba').first()).toBeVisible()
      await foto(page, 'paquetes', v, tema)
      await page.getByRole('button', { name: 'Nuevo paquete' }).click()
      await expect(page.getByRole('dialog')).toBeVisible()
      await foto(page, 'paquete-nuevo', v, tema)
      await page.getByRole('dialog').getByRole('button', { name: 'Cancelar' }).click()

      await navegarSinRecargar(page, `/publicidad/socios/${SOCIO}/importacion`)
      await page.getByLabel(/Planilla/).setInputFiles(CSV)
      await page.getByRole('button', { name: 'Revisar planilla' }).click()
      await expect(page.getByText('Error: El precio va con punto y dos decimales')).toBeVisible()
      await foto(page, 'importacion', v, tema)
      expect(errores).toEqual([])
      // R0 #639 H12: el camino visual no admite ninguna respuesta 4xx/5xx (el error de celda llega en un 200).
      expect(red, `respuestas 4xx/5xx: ${red.join(' | ')}`).toEqual([])
    })

    test(`socios visual error — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      await instalarDoble(page, { bandeja: 500 })
      await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])
      await navegarSinRecargar(page, '/publicidad/socios')
      await expect(page.getByRole('button', { name: /intentar/i })).toBeVisible()
      await foto(page, 'bandeja-error', v, tema)
      expect(errores).toEqual([])
      expect(red.length, `solo el 500 provocado: ${red.join(' | ')}`).toBeGreaterThan(0)
      expect(red.every((r) => r.startsWith('500 GET /api/v1/socios'))).toBe(true)
    })
  }
}
