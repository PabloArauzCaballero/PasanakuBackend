import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-132 · visual de parámetros en 3 viewports × 2 temas.
 * Red simulada declarada: este E2E verifica el renderizado y el flujo del navegador; la escritura y su persistencia
 * se verifican por separado en las pruebas de la API y el repositorio de `tarifas`.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const BASE = '**/tarifas/parametros'
// Operadores internos sintéticos: quién propuso y quién aprobó (contrato aditivo del 2026-11-24).
const PROPUSO = 'c1320000-0000-4000-8000-00000000a001'
const APROBO = 'c1320000-0000-4000-8000-00000000b002'
const VERSION = { id: 'v-1', codigo: 'DIAS_DE_GRACIA', valor: '5.000000', moneda: null, nivel: null, vigenteDesde: '2026-10-01T00:00:00Z', estado: 'APROBADA', propuestoPor: PROPUSO, aprobadoPor: APROBO }
const PROPUESTA = { id: 'v-2', codigo: 'DIAS_DE_GRACIA', valor: '6.000000', moneda: null, nivel: null, vigenteDesde: '2026-12-01T00:00:00Z', estado: 'PROPUESTA', propuestoPor: PROPUSO, aprobadoPor: null }
const PARAMETROS = [{ codigo: 'DIAS_DE_GRACIA', descripcion: 'Días de gracia', unidad: 'DIAS', porNivel: false, vigentes: [VERSION], propuestas: [PROPUESTA] }]
const HISTORIAL = [PROPUESTA, VERSION, { ...VERSION, id: 'v-0', valor: '4.000000', estado: 'RECHAZADA', aprobadoPor: null }]
// Doble de identidad (POST /usuarios-internos/nombres) con nombres sintéticos, no de personas reales.
const NOMBRES = [{ usuarioId: PROPUSO, nombre: 'Carla Gutiérrez Rojas' }, { usuarioId: APROBO, nombre: 'Luis Fernando Mamani Choque' }]
type Respuesta = { status: number; json: unknown }

// Grupos sintéticos (GET /grupos/backoffice): por iniciar reciben el cambio; en curso conservan lo congelado.
const grupo = (n: number, estado: string, fechaInicio: string | null) => ({ grupoId: `a0000000-0000-4000-8000-00000000000${n}`, codigo: `GRP-00${n}`, nombre: `Grupo sintético ${n}`, estado, montoAporte: '100.00', moneda: 'BOB', periodicidad: 'MENSUAL', cuposTotales: 10, cuposOcupados: n + 2, fechaInicio })
const GRUPOS = [grupo(1, 'ABIERTO_A_INSCRIPCION', '2027-01-15'), grupo(2, 'BORRADOR', null), grupo(3, 'EN_CURSO', '2026-10-01'), grupo(4, 'FINALIZADO', '2026-03-01')]

async function abrir(page: Page, catalogo: Respuesta = { status: 200, json: PARAMETROS }, nombres: Respuesta = { status: 200, json: NOMBRES }, grupos: Respuesta = { status: 200, json: GRUPOS }): Promise<void> {
  await page.route('**/grupos/backoffice**', (route) => route.fulfill(grupos))
  await page.route('**/usuarios-internos/nombres', (route) => route.fulfill(nombres))
  await page.route(BASE, (route) => route.fulfill(catalogo))
  await page.route(`${BASE}/DIAS_DE_GRACIA/versiones`, (route) => route.fulfill({ status: 200, json: HISTORIAL }))
  await iniciarSesionDePrueba(page, ['TARIFARIO_ADMINISTRAR'])
  await navegarSinRecargar(page, '/configuracion/parametros-financieros')
  await expect(page.getByRole('heading', { level: 1, name: 'Parámetros financieros' })).toBeVisible()
}

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`parámetros CU-132 — datos ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await abrir(page)
      await expect(page.getByText('5.000000')).toBeVisible()
      // L10: la propuesta también figura en la bandeja; se mira la de la ficha.
      await expect(page.getByRole('region', { name: 'Propuestas pendientes' }).getByText('6.000000')).toBeVisible()
      await page.getByRole('button', { name: 'Ver historial completo' }).click()
      await expect(page.getByText('Rechazada')).toBeVisible()
      // Abrir el historial desplaza la página; la captura de página completa dibujaría la barra fija a mitad de la imagen.
      await page.evaluate(() => window.scrollTo(0, 0))
      await expect.poll(() => page.evaluate(() => window.scrollY)).toBe(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/parametros/${viewport.nombre}.${tema}.png`, fullPage: true })
      // El valor y el nivel del historial se leen enteros: ninguna celda de la tabla los parte en dos líneas.
      const partidas = await page.locator('.tabla-historial td.num, .tabla-historial td.nivel').evaluateAll((celdas) =>
        celdas.filter((celda) => {
          const lineas = new Set<number>()
          const nodos = document.createTreeWalker(celda, NodeFilter.SHOW_TEXT)
          for (let n = nodos.nextNode(); n; n = nodos.nextNode()) {
            if (!n.textContent?.trim()) continue
            const r = document.createRange(); r.selectNodeContents(n)
            for (const c of Array.from(r.getClientRects())) lineas.add(Math.round(c.top))
          }
          return lineas.size > 1
        }).length)
      expect(partidas, `${viewport.nombre} ${tema}: valor y nivel sin partir`).toBe(0)
      const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(desborde, `${viewport.nombre} ${tema}: sin desborde horizontal`).toBeLessThanOrEqual(0)
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}

test('parámetros CU-132 — el formulario asocia errores locales a sus campos', async ({ page }) => {
  await abrir(page)
  await page.getByRole('button', { name: 'Proponer cambio' }).click()
  await page.getByRole('button', { name: 'Registrar propuesta' }).click()
  await expect(page.getByLabel('Valor (decimal)')).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByLabel('Fuente de la decisión')).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByText('Ingresá un decimal no negativo, con hasta 10 dígitos y 6 decimales.')).toBeVisible()
})

const CAPTURAS = '../../.playwright/backoffice/visual/parametros'

test('parámetros CU-132 — cargando: esqueleto con nombre accesible y la pantalla ocupada (tablet oscuro)', async ({ page }) => {
  await page.setViewportSize({ width: 834, height: 1194 })
  await page.emulateMedia({ colorScheme: 'dark' })
  let liberar!: () => void
  const espera = new Promise<void>((resolver) => { liberar = resolver })
  await page.route('**/usuarios-internos/nombres', (route) => route.fulfill({ status: 200, json: NOMBRES }))
  await page.route(BASE, async (route) => { await espera; await route.fulfill({ status: 200, json: PARAMETROS }) })
  await iniciarSesionDePrueba(page, ['TARIFARIO_ADMINISTRAR'])
  await navegarSinRecargar(page, '/configuracion/parametros-financieros')
  await expect(page.getByRole('heading', { level: 1, name: 'Parámetros financieros' })).toBeVisible()
  await expect(page.getByRole('status', { name: 'Cargando el catálogo de parámetros…' })).toBeVisible()
  await expect(page.locator('section.pantalla')).toHaveAttribute('aria-busy', 'true')
  await page.screenshot({ path: `${CAPTURAS}/estado-cargando.tablet.dark.png`, fullPage: true })
  liberar()
  await expect(page.getByText('5.000000')).toBeVisible()
  await expect(page.locator('section.pantalla')).toHaveAttribute('aria-busy', 'false')
})

test('parámetros CU-132 — vacío orienta (móvil claro)', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await abrir(page, { status: 200, json: [] })
  await expect(page.getByText('No hay parámetros disponibles.')).toBeVisible()
  await page.screenshot({ path: `${CAPTURAS}/estado-vacio.movil.light.png`, fullPage: true })
})

test('parámetros CU-132 — error accionable con reintento (escritorio oscuro)', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.emulateMedia({ colorScheme: 'dark' })
  await abrir(page, { status: 503, json: { codigo: 'X', mensaje: 'detalle interno', trazaId: 'traza-e2e' } })
  await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
  await expect(page.getByText('detalle interno')).toHaveCount(0)
  await page.screenshot({ path: `${CAPTURAS}/estado-error.escritorio.dark.png`, fullPage: true })
})

test('parámetros CU-132 — propuesta abierta con errores por campo (tablet claro)', async ({ page }) => {
  await page.setViewportSize({ width: 834, height: 1194 })
  await abrir(page)
  await page.getByRole('button', { name: 'Proponer cambio' }).click()
  await page.getByRole('button', { name: 'Registrar propuesta' }).click()
  await expect(page.getByLabel('Valor (decimal)')).toHaveAttribute('aria-invalid', 'true')
  await page.screenshot({ path: `${CAPTURAS}/propuesta-con-errores.tablet.light.png`, fullPage: true })
})

const CONTRATO = '../../docs/trabajo/2026-11-23-continuar-traspaso/evidencia/contrato'

for (const [viewport, tema] of [[VIEWPORTS[0], 'light'], [VIEWPORTS[2], 'dark']] as const) {
  test(`parámetros CU-132 — quién propuso y quién aprobó (${viewport.nombre} × ${tema})`, async ({ page }) => {
    await page.setViewportSize({ width: viewport.width, height: viewport.height })
    await page.emulateMedia({ colorScheme: tema })
    await abrir(page)
    const rige = page.getByRole('region', { name: 'Versiones vigentes' })
    await expect(page.getByText('Falta la segunda firma').first()).toBeVisible()
    await page.getByRole('button', { name: 'Ver historial completo' }).click()
    const historial = page.getByRole('table')
    await expect(historial.getByRole('row').filter({ hasText: '4.000000' })).toContainText('Nadie: se rechazó')
    await expect(historial.getByRole('row').filter({ hasText: '5.000000' })).toContainText('Luis Fernando Mamani Choque')
    await expect(page.getByText('todavía no publica quién la propuso')).toHaveCount(0)
    await expect(rige).toContainText('Carla Gutiérrez Rojas')
    await expect(rige).toContainText('Luis Fernando Mamani Choque')
    await page.evaluate(() => window.scrollTo(0, 0))
    await expect.poll(() => page.evaluate(() => window.scrollY)).toBe(0)
    await page.screenshot({ path: `${CONTRATO}/parametros-propuso-aprobo.${viewport.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
  })
}

const NOMBRE_OPERADOR = '../../docs/trabajo/2026-11-23-continuar-traspaso/evidencia/nombre-operador'

for (const [viewport, tema] of [[VIEWPORTS[2], 'light'], [VIEWPORTS[2], 'dark'], [VIEWPORTS[0], 'light']] as const) {
  test(`parámetros CU-132 — nombre del operador en vez del identificador (${viewport.nombre} × ${tema})`, async ({ page }) => {
    const errores: string[] = []
    page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
    await page.setViewportSize({ width: viewport.width, height: viewport.height })
    await page.emulateMedia({ colorScheme: tema })
    await abrir(page)
    const rige = page.getByRole('region', { name: 'Versiones vigentes' })
    await expect(rige).toContainText('Carla Gutiérrez Rojas')
    await expect(rige).toContainText('Luis Fernando Mamani Choque')
    await expect(rige.getByText('Carla Gutiérrez Rojas')).toHaveAttribute('title', `Identificador interno del operador: ${PROPUSO}`)
    await page.getByRole('button', { name: 'Ver historial completo' }).click()
    await expect(page.getByRole('table').getByRole('row').filter({ hasText: '5.000000' })).toContainText('Luis Fernando Mamani Choque')
    await page.evaluate(() => window.scrollTo(0, 0))
    await expect.poll(() => page.evaluate(() => window.scrollY)).toBe(0)
    await page.screenshot({ path: `${NOMBRE_OPERADOR}/parametros-nombre-operador.${viewport.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
    const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
    expect(desborde, 'sin desborde horizontal').toBeLessThanOrEqual(0)
    expect(errores, 'consola sin errores').toEqual([])
  })
}

test('parámetros CU-132 — si identidad no responde, «Operador no disponible» sin romper la pantalla (escritorio claro)', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await abrir(page, undefined, { status: 503, json: { codigo: 'X', mensaje: 'detalle interno', trazaId: 'traza-e2e' } })
  const rige = page.getByRole('region', { name: 'Versiones vigentes' })
  await expect(rige.getByText('Operador no disponible')).toHaveCount(2)
  await expect(rige.getByText('Operador no disponible').first()).toHaveAttribute('title', `Identificador interno del operador: ${PROPUSO}`)
  await expect(page.getByText('5.000000')).toBeVisible()
  await expect(page.getByText('detalle interno')).toHaveCount(0)
  await page.screenshot({ path: `${NOMBRE_OPERADOR}/parametros-nombre-no-disponible.escritorio.light.png`, fullPage: true, animations: 'disabled' })
})

// ---- F3.S8.M4 · «qué grupos afecta»: datos en 3 viewports × 2 temas y los demás estados ----
const GRUPOS_VISTA = '../../.playwright/backoffice/visual/parametros/grupos'

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`parámetros — qué grupos afecta, datos ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await abrir(page)
      const region = page.getByRole('region', { name: 'Qué grupos afecta un cambio' })
      await expect(region.getByText('2 grupos recibirían el cambio · 1 grupo conserva lo congelado')).toBeVisible()
      await expect(region.getByRole('list', { name: 'Grupos que recibirían el cambio' }).getByRole('listitem')).toHaveCount(2)
      // Decisión del dueño (2026-12-30): solo se listan los que recibirían el cambio; los demás van en el recuento.
      await expect(region.getByRole('list', { name: 'Grupos que conservan lo congelado' })).toHaveCount(0)
      await expect(region.getByText('1 grupo terminado no cuenta.')).toBeVisible()
      await region.scrollIntoViewIfNeeded()
      await region.screenshot({ path: `${GRUPOS_VISTA}/datos.${viewport.nombre}.${tema}.png`, animations: 'disabled' })
      const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(desborde, `${viewport.nombre} ${tema}: sin desborde horizontal`).toBeLessThanOrEqual(0)
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}

test('parámetros — qué grupos afecta, vacío orienta (móvil claro)', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await abrir(page, undefined, undefined, { status: 200, json: [] })
  const region = page.getByRole('region', { name: 'Qué grupos afecta un cambio' })
  await expect(region.getByText('Todavía no hay grupos en la plataforma.')).toBeVisible()
  await expect(region.getByText('Cuando una persona organizadora cree el primero')).toBeVisible()
  await region.screenshot({ path: `${GRUPOS_VISTA}/vacio.movil.light.png`, animations: 'disabled' })
})

test('parámetros — qué grupos afecta, ninguno por iniciar (tablet oscuro)', async ({ page }) => {
  await page.setViewportSize({ width: 834, height: 1194 })
  await page.emulateMedia({ colorScheme: 'dark' })
  await abrir(page, undefined, undefined, { status: 200, json: [grupo(3, 'EN_CURSO', '2026-10-01')] })
  const region = page.getByRole('region', { name: 'Qué grupos afecta un cambio' })
  await expect(region.getByText('Ningún grupo está por iniciar: un cambio aprobado hoy no afecta a nadie todavía.')).toBeVisible()
  await region.screenshot({ path: `${GRUPOS_VISTA}/ninguno-por-iniciar.tablet.dark.png`, animations: 'disabled' })
})

test('parámetros — qué grupos afecta, cargando con nombre accesible (escritorio claro)', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  let liberar!: () => void
  const espera = new Promise<void>((resolver) => { liberar = resolver })
  await page.route('**/grupos/backoffice**', async (route) => { await espera; await route.fulfill({ status: 200, json: GRUPOS }) })
  await page.route('**/usuarios-internos/nombres', (route) => route.fulfill({ status: 200, json: NOMBRES }))
  await page.route(BASE, (route) => route.fulfill({ status: 200, json: PARAMETROS }))
  await iniciarSesionDePrueba(page, ['TARIFARIO_ADMINISTRAR'])
  await navegarSinRecargar(page, '/configuracion/parametros-financieros')
  const region = page.getByRole('region', { name: 'Qué grupos afecta un cambio' })
  await expect(region.getByRole('status', { name: 'Cargando los grupos que afecta un cambio…' })).toBeVisible()
  await region.screenshot({ path: `${GRUPOS_VISTA}/cargando.escritorio.light.png`, animations: 'disabled' })
  liberar()
  await expect(region.getByText('2 grupos recibirían el cambio')).toBeVisible()
})

test('parámetros — qué grupos afecta, error accionable sin el detalle del backend (escritorio oscuro)', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await page.emulateMedia({ colorScheme: 'dark' })
  await abrir(page, undefined, undefined, { status: 503, json: { codigo: 'X', mensaje: 'detalle interno', trazaId: 'traza-e2e' } })
  const region = page.getByRole('region', { name: 'Qué grupos afecta un cambio' })
  await expect(region.getByText('No se pudo cargar la lista de grupos.')).toBeVisible()
  await expect(region.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
  await expect(page.getByText('detalle interno')).toHaveCount(0)
  await region.screenshot({ path: `${GRUPOS_VISTA}/error.escritorio.dark.png`, animations: 'disabled' })
})

test('parámetros — qué grupos afecta, sin permiso lo dice y el resto de la pantalla sigue (tablet claro)', async ({ page }) => {
  await page.setViewportSize({ width: 834, height: 1194 })
  await abrir(page, undefined, undefined, { status: 403, json: { codigo: 'X', mensaje: 'detalle interno' } })
  const region = page.getByRole('region', { name: 'Qué grupos afecta un cambio' })
  await expect(region.getByText('Tu rol no puede ver los grupos.')).toBeVisible()
  await expect(region.getByText('necesita AUDITORIA_LEER')).toBeVisible()
  await expect(page.getByText('5.000000')).toBeVisible()
  await expect(page.getByText('detalle interno')).toHaveCount(0)
  await region.screenshot({ path: `${GRUPOS_VISTA}/sin-permiso.tablet.light.png`, animations: 'disabled' })
})
