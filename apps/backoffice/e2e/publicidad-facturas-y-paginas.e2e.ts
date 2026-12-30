import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * CU-114 (corregir una factura) y CU-186/CU-187 (páginas de enlaces y aperturas): prueba visual en 3 anchos × 2 temas.
 * **Las respuestas de `publicidad` son un doble declarado** con la forma del contrato; datos sintéticos.
 */
const json = (cuerpo: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
const fin = (sufijo: string) => (u: URL) => u.pathname.endsWith(`/api/v1${sufijo}`)

const factura = (i: number, extra: Record<string, unknown> = {}) => ({
  facturaPublicidadId: `00000000-0000-4000-8000-00000000011${i}`, razonSocial: `Comercio sintético ${i}`, periodo: '2026-11',
  montoTotal: '1250.00', moneda: 'BOB', generadaEn: '2026-12-01T12:00:00Z', conCobros: false, acreditada: false, ...extra,
})
const NOTA = { notaId: '00000000-0000-4000-8000-000000000a01', facturaPublicidadId: factura(1).facturaPublicidadId, monto: '1250.00', moneda: 'BOB', estado: 'PENDIENTE' }
const FACTURAS = [
  factura(1, { correccion: NOTA, motivo: 'Se liquidó dos veces el consumo de noviembre', pedidaPorMi: false }),
  factura(2),
  factura(3, { conCobros: true }),
  factura(4, { acreditada: true, correccion: { ...NOTA, estado: 'APROBADA' }, motivo: 'Importe equivocado', pedidaPorMi: false }),
]

const PAGINA_ID = '00000000-0000-4000-8000-000000000186'
const BLOQUES = [
  { tipo: 'TITULO', texto: 'AportaYa en la feria de emprendedores' },
  { tipo: 'TEXTO', texto: 'Armá tu grupo y seguí cada aporte desde el teléfono.' },
  { tipo: 'ENLACE', texto: 'Cómo funciona', destino: 'https://aportaya.example/como-funciona' },
]
const PAGINA = {
  paginaId: PAGINA_ID, codigo: 'Kx7mPq2RtZ', nombre: 'Feria de diciembre', borrador: BLOQUES, version: 2,
  publicada: { versionId: 'v-1', numero: 1, estado: 'PUBLICADA', bloques: BLOQUES, creadaPor: 'u-1', creadaEn: '2026-12-02T12:00:00Z' },
  pendiente: null, urlPublica: 'https://aportaya.example/p/Kx7mPq2RtZ', creadoPor: 'u-1', creadoEn: '2026-12-01T12:00:00Z', actualizadoEn: '2026-12-02T12:00:00Z',
}
const APERTURAS = { desde: '2026-11-28', hasta: '2026-12-27', dias: [{ dia: '2026-12-26', vistas: 40, clics: 12, escaneos: 5, robots: 3 }, { dia: '2026-12-27', vistas: 18, clics: 7, escaneos: 2, robots: 1 }] }

const vigilar = (page: Page) => {
  const errores: string[] = []
  page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
  page.on('pageerror', (e) => errores.push(e.message))
  return errores
}
const recorrer = async (page: Page, cu: string, nombre: string) => {
  for (const v of Object.keys(VIEWPORTS) as Viewport[]) for (const t of TEMAS) await capturar(page, cu, nombre, v, t)
}

test('facturas de publicidad: lista y aprobación de una corrección', async ({ page }) => {
  const errores = vigilar(page)
  await page.route(fin('/publicidad/facturas'), (r) => r.fulfill(json({ aprobacionHabilitada: true, items: FACTURAS })))
  await page.route((u) => u.pathname.endsWith('/resolucion'), (r) => r.fulfill(json({ ...NOTA, estado: 'APROBADA' })))
  await abrirSesionDePruebaYNavegar(page, ['PUBLICIDAD_LIQUIDAR', 'PUBLICIDAD_ANUNCIANTES'], 'OPERADOR', '/publicidad/facturas')
  await expect(page.getByText('Comercio sintético 2').first()).toBeVisible()
  await recorrer(page, 'cu114', 'facturas')
  await page.getByRole('button', { name: /^Aprobar la corrección/ }).first().click()
  const dialogo = page.getByRole('dialog', { name: 'Aprobar la corrección' })
  await expect(dialogo.getByText('No se puede deshacer')).toBeVisible()
  await recorrer(page, 'cu114', 'facturas-aprobar')
  await dialogo.getByRole('button', { name: 'Aprobar' }).click()
  await expect(dialogo).toBeHidden()
  await expect(page.getByText('Corrección aprobada.')).toBeVisible()
  expect(errores).toEqual([])
})

test('facturas de publicidad: con la aprobación apagada se explica y no se ofrece aprobar', async ({ page }) => {
  const errores = vigilar(page)
  await page.route(fin('/publicidad/facturas'), (r) => r.fulfill(json({ aprobacionHabilitada: false, items: FACTURAS })))
  await abrirSesionDePruebaYNavegar(page, ['PUBLICIDAD_LIQUIDAR', 'PUBLICIDAD_ANUNCIANTES'], 'OPERADOR', '/publicidad/facturas')
  await expect(page.getByText('no se puede aprobar ninguna corrección')).toBeVisible()
  await expect(page.getByRole('button', { name: /^Aprobar la corrección/ })).toHaveCount(0)
  await recorrer(page, 'cu114', 'facturas-apagada')
  expect(errores).toEqual([])
})

test('página de enlaces: borrador, vista previa y aperturas', async ({ page }) => {
  const errores = vigilar(page)
  await page.route(fin(`/paginas-de-enlaces/${PAGINA_ID}`), (r) => r.fulfill(json(PAGINA)))
  await page.route((u) => u.pathname.endsWith('/versiones'), (r) => r.fulfill(json({ items: [PAGINA.publicada] })))
  await page.route((u) => u.pathname.endsWith('/estadisticas'), (r) => r.fulfill(json(APERTURAS)))
  await page.route(fin('/usuarios-internos/nombres'), (r) => r.fulfill(json([{ usuarioId: 'u-1', nombre: 'Operadora Sintética' }])))
  await abrirSesionDePruebaYNavegar(page, ['ver:enlaces', 'ENLACES_GESTIONAR', 'ENLACES_APROBAR'], 'OPERADOR', `/enlaces/paginas/${PAGINA_ID}`)
  await expect(page.getByText('Cómo funciona').first()).toBeVisible()
  await expect(page.getByRole('region', { name: /Aperturas/ })).toBeVisible()
  await recorrer(page, 'cu186', 'ficha-de-pagina')
  expect(errores).toEqual([])
})
