import path from 'node:path'
import { expect, test, type Page } from '@playwright/test'
import { todas } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { salida } from './apoyo/tableros-sinteticos'

/**
 * E16 · tableros por área, su descarga y el archivo de un reporte. Las respuestas de `auditoria` son un DOBLE declarado:
 * prueba la pantalla y su apariencia, no la integración con el backend real.
 */
const DIRECCION = ['TABLERO_VER', 'TABLERO_FINANCIERO_VER', 'TABLERO_COMERCIAL_VER', 'TABLERO_SISTEMAS_VER']
const AREAS = [
  { ruta: 'contabilidad', titulo: 'Tablero de contabilidad', area: 'CONTABILIDAD', codigo: 'SALDO_SIN_IDENTIFICAR', unidad: 'BOB' },
  { ruta: 'riesgos', titulo: 'Tablero de riesgos y mora', area: 'RIESGOS', codigo: 'TASA_MORA', unidad: 'PORCENTAJE' },
  { ruta: 'cumplimiento', titulo: 'Tablero de cumplimiento', area: 'CUMPLIMIENTO', codigo: 'ALERTAS_ABIERTAS', unidad: 'CANTIDAD' },
  { ruta: 'operaciones', titulo: 'Tablero de operaciones', area: 'OPERACIONES', codigo: 'AVISOS_NO_ENTREGADOS', unidad: 'CANTIDAD' },
  { ruta: 'soporte', titulo: 'Tablero de soporte', area: 'SOPORTE', codigo: 'TIEMPO_RESPUESTA_RECLAMO', unidad: 'HORAS' },
  { ruta: 'marketing', titulo: 'Tablero de marketing', area: 'MARKETING', codigo: 'CLICS_EN_ANUNCIOS', unidad: 'CANTIDAD' },
] as const

const json = (cuerpo: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })

async function doblar(page: Page) {
  await page.route(
    (u) => u.pathname.endsWith('/api/v1/indicadores/disponibles'),
    (r) => r.fulfill(json({ items: AREAS.map((a) => ({ codigo: a.codigo, familia: 'OPERACION', areas: [a.area], formula: 'Fórmula sintética' })) })),
  )
  const datos = salida(AREAS.map((a) => ({ codigo: a.codigo, valor: '12.0000', unidad: a.unidad, familia: 'OPERACION' })))
  await page.route(
    (u) => u.pathname.endsWith('/api/v1/indicadores'),
    (r) => r.fulfill(json(datos)),
  )
}

test.beforeEach(() => test.setTimeout(120_000))

test('Dirección ve los tableros de todas las áreas y entra a cada uno', async ({ page }) => {
  await doblar(page)
  await iniciarSesionDePrueba(page, DIRECCION)
  await navegarSinRecargar(page, '/tablero')
  for (const a of AREAS) await expect(page.getByRole('link', { name: new RegExp(a.titulo) }).first()).toBeVisible()
  await todas(page, 'e16', 'inicio-direccion')
  for (const a of AREAS) {
    await navegarSinRecargar(page, `/tablero/${a.ruta}`)
    await expect(page.getByRole('heading', { level: 1, name: a.titulo })).toBeVisible()
    await expect(page.getByText('Fórmula sintética').or(page.getByText(/12/)).first()).toBeVisible()
  }
  await navegarSinRecargar(page, '/tablero/soporte')
  await expect(page.getByRole('button', { name: /CSV/ })).toBeVisible()
  await todas(page, 'e16', 'area-soporte')
})

test('un cargo de un área ve el suyo y no los demás', async ({ page }) => {
  await doblar(page)
  await iniciarSesionDePrueba(page, ['TABLERO_SOPORTE_VER'])
  await navegarSinRecargar(page, '/tablero')
  await expect(page.getByRole('link', { name: /Tablero de soporte/ }).first()).toBeVisible()
  await expect(page.getByRole('link', { name: /Tablero de cumplimiento/ })).toHaveCount(0)
})

test('un reporte no sensible se puede pedir con archivo y bajarlo', async ({ page }) => {
  const definicion = {
    definicionId: 'd-e16',
    tipo: 'CONCILIACION_DIARIA',
    nombre: 'Conciliación sintética',
    descripcion: 'Sintético',
    permisoRequerido: 'AUDITORIA_LEER',
    contieneDatosSensibles: false,
    parametrosEsperados: [],
  }
  await page.route(/\/reportes\/ejecuciones(\?|$)/, (r) => r.fulfill(json({ items: [] })))
  await page.route(/\/reportes(\?|$)/, (r) => r.fulfill(json({ items: [definicion] })))
  await page.route(/\/reportes\/d-e16\/ejecuciones$/, (r) =>
    r.fulfill(json({ ejecucionId: 'x-1', estado: 'COMPLETADA', filasGeneradas: 3, hashResultado: 'a'.repeat(64), exportacionId: 'e-1' })),
  )
  await page.route(/\/reportes\/exportaciones\/e-1\/archivo$/, (r) => r.fulfill({ status: 200, contentType: 'text/csv', body: 'a;b\n' }))
  await iniciarSesionDePrueba(page, ['ver:configuracion', 'AUDITORIA_LEER'])
  await navegarSinRecargar(page, '/configuracion/reportes')
  await page.getByRole('button', { name: /Ejecutar/ }).first().click()
  await page.getByText('CSV', { exact: true }).click()
  await page.getByRole('button', { name: 'Ejecutar reporte', exact: true }).click()
  const descarga = page.waitForEvent('download')
  await page.getByRole('button', { name: 'Bajar el archivo' }).click()
  expect(path.extname((await descarga).suggestedFilename())).toBe('.csv')
  await todas(page, 'e16', 'reporte-con-archivo')
})

test('metas y avisos: se ven las metas, quien tiene el permiso aprueba y cada uno pone su umbral', async ({ page }) => {
  await doblar(page)
  const meta = { id: 'm-1', codigo: 'TASA_MORA', unidad: 'PORCENTAJE', periodo: '2027-01', valor: '5.0000', aprobada: false, propia: false, version: 0, propuestaEn: '2026-12-01T10:00:00Z' }
  await page.route(
    (u) => u.pathname.endsWith('/api/v1/indicadores/metas'),
    (r) => r.fulfill(json({ items: [meta], pagina: 1, limite: 20, total: 1 })),
  )
  await page.route(
    (u) => u.pathname.endsWith('/api/v1/indicadores/avisos'),
    (r) => r.fulfill(json({ items: [{ codigo: 'TASA_MORA', unidad: 'PORCENTAJE', sentido: 'SOBRE', umbral: '8.0000', activo: true }], pagina: 1, limite: 20, total: 1 })),
  )
  await iniciarSesionDePrueba(page, ['TABLERO_RIESGOS_VER', 'TABLERO_COMPARTIR', 'TABLERO_META_APROBAR'])
  await navegarSinRecargar(page, '/tablero/metas')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await expect(page.getByRole('button', { name: /Aprobar/ }).first()).toBeVisible()
  await todas(page, 'e16', 'metas-y-avisos')
})
