import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Condición 176 · lo que se escribe en un buscador de personas vive en memoria: no va a la dirección, al historial, al
 * almacenamiento, al título ni a la red. **Contra dobles declarados (regla 65)**: Prism y expedientes sintéticos.
 */
const TEXTO = 'p1@ejemplo.invalid'
const EXPEDIENTE = { verificacionId: '0f6199ea-0000-4000-8000-000000000001', usuarioId: '0f6199ea-0000-4000-8000-0000000000a1', nombreCompleto: 'Juana Sintética Quispe', telefono: '+59170000101', correo: TEXTO, documento: 'CI SC', estado: 'EN_REVISION', iniciadaEn: '2026-10-20T13:10:00Z', fechaExpiracionDocumento: '2031-08-08', documentoVigente: true, fotos: [] }
const PERMISOS = ['ADMIN_PLATAFORMA', 'CUMPLIMIENTO_ALERTAS', 'CUMPLIMIENTO_CASOS', 'BLOQUEO_AUTORIDAD_LEVANTAR', 'BLOQUEO_AUTORIDAD_REGISTRAR', 'INCUMPLIMIENTO_RESOLVER', 'PARTICIPANTES_LEER', 'AUDITORIA_LEER', 'CONTABILIDAD_ERP_ACTIVOS_FIJOS', 'CONTABILIDAD_ERP_COBRAR', 'CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PRESUPUESTO', 'CONVERSACIONES_MODERAR', 'ENTREGA_EJECUTAR', 'PERMISOS_INTERNOS_LEER', 'PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_MODERAR', 'RECARGA_VER', 'RECLAMO_VER', 'ROLES_INTERNOS_LEER', 'SEGURIDAD_ACCESO_RESTABLECER', 'TABLERO_SISTEMAS_VER', 'TARIFARIO_ADMINISTRAR', 'USUARIOS_INTERNOS_GESTIONAR', 'USUARIOS_INTERNOS_LEER', 'ACCESOS_ADMINISTRAR', 'VERIFICACION_RESOLVER', 'ver:admisiones', 'ver:configuracion', 'ver:contabilidad', 'ver:cumplimiento', 'ver:grupos', 'ver:operacion', 'ver:publicidad', 'ver:sistemas', 'ver:tablero']
/** Todas las rutas del menú con buscador de listado, menos el catálogo de datos y la ayuda, que no buscan personas. */
const RUTAS = ['/admisiones', '/grupos', '/operacion/recargas', '/operacion/reclamos', '/operacion/custodia', '/operacion/cierres-diarios', '/operacion/reversos', '/operacion/desembolsos', '/operacion/estado', '/cumplimiento/verificaciones', '/cumplimiento/alertas', '/cumplimiento/casos', '/cumplimiento/actas', '/cumplimiento/bloqueos', '/cumplimiento/descargos', '/cumplimiento/uif/reportes', '/cumplimiento/uif/requerimientos', '/cumplimiento/continuidad', '/cumplimiento/riesgos/eventos', '/cumplimiento/seguridad/incidentes', '/contabilidad/presupuesto', '/contabilidad/compras', '/contabilidad/cobros', '/publicidad/anunciantes', '/publicidad/socios', '/publicidad/campanas', '/publicidad/moderacion', '/publicidad/chat', '/configuracion/tarifario', '/configuracion/mensajeria', '/acceso/recuperaciones', '/sistemas/usuarios-internos', '/sistemas/roles-internos', '/sistemas/permisos-internos', '/sistemas/bitacora', '/sistemas/servicios', '/sistemas/despliegues', '/sistemas/base-de-datos', '/sistemas/respaldos', '/sistemas/proveedores', '/sistemas/outbox', '/sistemas/webhooks', '/sistemas/incidentes', '/sistemas/operaciones', '/sistemas/catalogos-operativos']

/** Todo lo que un script de la página puede leer después: se anota también en cada entrada del historial que se visita. */
async function rastro(page: Page): Promise<string> {
  const todo = await page.evaluate(() => JSON.stringify([location.href, history.state, document.title, { ...sessionStorage }, { ...localStorage }, (window as unknown as { visitadas?: unknown[] }).visitadas]))
  return decodeURIComponent(todo.replace(/%(?![0-9a-f]{2})/gi, '%25'))
}

async function abrir(page: Page): Promise<string[]> {
  const pedidos: string[] = []
  page.on('request', (r) => pedidos.push(`${decodeURIComponent(r.url())} ${r.postData() ?? ''}`))
  await page.addInitScript(() => {
    const visitadas: unknown[] = []
    ;(window as unknown as { visitadas: unknown[] }).visitadas = visitadas
    window.addEventListener('popstate', (e) => visitadas.push([location.href, e.state as unknown]), true)
    for (const metodo of ['pushState', 'replaceState'] as const) {
      const original = history[metodo].bind(history)
      history[metodo] = (estado: unknown, t: string, url?: string | URL | null) => {
        visitadas.push([String(url), structuredClone(estado)])
        original(estado, t, url)
      }
    }
  })
  await page.route((u) => u.pathname === '/api/v1/identidad/verificaciones', (r) => r.fulfill({ status: 200, json: [EXPEDIENTE] }))
  // Un 401 del doble refresca la sesión: el refresco devuelve los mismos permisos, no los del ejemplo.
  const acceso = `e2e.${Buffer.from(JSON.stringify({ permisos: PERMISOS, rol: 'PLATAFORMA', sub: 'e2e' })).toString('base64url')}.firma`
  await page.route('**/sesion/refrescar', (r) => r.fulfill({ status: 200, json: { acceso, permisos: PERMISOS, rol: 'PLATAFORMA' } }))
  await iniciarSesionDePrueba(page, PERMISOS, 'PLATAFORMA')
  return pedidos
}

test('buscar un correo y abrir la ficha enseguida, salir y volver atrás: el historial no lo tiene', async ({ page }) => {
  const pedidos = await abrir(page)
  await navegarSinRecargar(page, '/cumplimiento/verificaciones')
  const fila = page.getByRole('link', { name: 'Revisar el expediente de Juana Sintética Quispe' })
  await expect(fila).toBeVisible()
  await page.getByRole('searchbox').fill(TEXTO)
  await fila.click()
  await expect(page.getByRole('heading', { level: 1, name: 'Juana Sintética Quispe' })).toBeVisible()
  expect(await rastro(page)).not.toContain(TEXTO)

  await page.goBack()
  await expect(page.getByRole('searchbox')).toHaveValue('')
  expect(await rastro(page)).not.toContain(TEXTO)
  await page.goForward()
  await expect(page.getByRole('heading', { level: 1, name: 'Juana Sintética Quispe' })).toBeVisible()

  await page.getByRole('button', { name: 'Salir' }).click()
  await expect(page).toHaveURL(/\/ingreso/)
  for (let i = 0; i < 2; i++) {
    const antes = await page.evaluate(() => (window as unknown as { visitadas: unknown[] }).visitadas.length)
    await page.evaluate(() => history.back())
    await expect.poll(() => page.evaluate(() => (window as unknown as { visitadas: unknown[] }).visitadas.length)).toBeGreaterThan(antes)
  }
  expect(await rastro(page)).not.toContain(TEXTO)
  expect(pedidos.filter((p) => p.includes(TEXTO))).toEqual([])
})

test('ningún buscador de listado deja lo escrito fuera de la memoria', async ({ page }) => {
  test.setTimeout(240_000)
  const pedidos = await abrir(page)
  const sinBuscador: string[] = []
  const conRastro: string[] = []
  for (const ruta of RUTAS) {
    // Cada pantalla responde por lo suyo, no por lo que dejó la anterior.
    await page.evaluate(() => ((window as unknown as { visitadas: unknown[] }).visitadas.length = 0))
    await navegarSinRecargar(page, ruta)
    await expect(page, 'la sesión de prueba tiene permiso').toHaveURL(new RegExp(`${ruta}$`))
    const buscador = page.locator('main').getByRole('searchbox').first()
    if (!(await buscador.waitFor({ state: 'visible', timeout: 10_000 }).then(() => true, () => false))) {
      sinBuscador.push(ruta)
      continue
    }
    await buscador.fill(TEXTO)
    // «Limpiar» aparece cuando la búsqueda ya se aplicó.
    await expect(page.getByRole('button', { name: /^Limpiar/ }).first()).toBeVisible()
    if ((await rastro(page)).includes(TEXTO)) conRastro.push(ruta)
    // La dirección cambia antes que la pantalla: recién sin ese buscador se terminó de salir.
    await navegarSinRecargar(page, '/tablero')
    await expect(buscador).toHaveCount(0)
    if ((await rastro(page)).includes(TEXTO) && !conRastro.includes(ruta)) conRastro.push(`${ruta} al salir`)
  }
  expect({ conRastro, sinBuscador }).toEqual({ conRastro: [], sinBuscador: [] })
  expect(pedidos.filter((p) => p.includes(TEXTO))).toEqual([])
})

test('el buscador de la cabecera no guarda lo buscado en el navegador', async ({ page }) => {
  await abrir(page)
  await page.getByRole('combobox', { name: 'Buscar en el backoffice' }).fill('outbox')
  await page.getByRole('option').first().click()
  await expect(page).toHaveURL(/\/sistemas\/outbox/)
  expect(await page.evaluate(() => JSON.stringify([{ ...sessionStorage }, { ...localStorage }, history.state]))).not.toContain('outbox')
})
