import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * L11 · H3.S4.M1 · prueba visual de Mensajería (estado por canal, plantillas con revisión, envíos), los diálogos
 * «Revisar» y «Nueva plantilla», y el alta de proveedor en Sistemas → Proveedores: 3 viewports × 2 temas, con desborde
 * horizontal y contraste (axe) medidos por `capturar`, y errores de consola que hacen fallar la prueba.
 *
 * **Las respuestas de `notificaciones`, `aportes` y `tarifas` son un DOBLE DECLARADO** (`page.route`, regla 65) con las
 * formas exactas de `notificaciones.yaml` 1.2.0. Prueban que las pantallas dibujan lo que el contrato devuelve; la
 * persistencia y los cuatro ojos los prueban `CU80PlantillasConRevisionTest` y `CU83AltaYEstadoDeProveedoresTest`
 * contra PostgreSQL. Todos los datos son sintéticos.
 */
const PERMISOS = ['ver:configuracion', 'AUDITORIA_LEER', 'ver:sistemas', 'ADMIN_PLATAFORMA']
const ROL = 'PLATAFORMA'

const ESTADO = {
  despachoHabilitado: false,
  canales: [
    { canal: 'CORREO', estado: 'ACTIVO', proveedoresActivos: 1, proveedoresInactivos: 0 },
    { canal: 'SMS', estado: 'INACTIVO', proveedoresActivos: 0, proveedoresInactivos: 2 },
    { canal: 'WHATSAPP', estado: 'SIN_CONFIGURAR', proveedoresActivos: 0, proveedoresInactivos: 0 },
    { canal: 'PUSH', estado: 'SIMULADO', proveedoresActivos: 0, proveedoresInactivos: 0 },
  ],
}
const plantilla = (n: number, extra: Record<string, unknown>) => ({
  plantillaId: `00000000-0000-4000-8000-0000000001${String(n).padStart(2, '0')}`,
  versionId: `00000000-0000-4000-8000-0000000002${String(n).padStart(2, '0')}`,
  codigo: 'AVISO_DE_CUOTA',
  evento: 'CUOTA_POR_VENCER',
  canal: 'CORREO',
  categoriaProveedor: 'UTILIDAD',
  estadoAprobacion: 'APROBADA',
  activa: true,
  version: 1,
  idioma: 'es-BO',
  vigenteDesde: '2026-11-01T00:00:00Z',
  ...extra,
})
const PENDIENTE = plantilla(3, { version: 3, estadoRevision: 'PENDIENTE', activa: false, estadoAprobacion: 'PENDIENTE' })
const PLANTILLAS = {
  items: [
    PENDIENTE,
    plantilla(2, { version: 2, estadoRevision: 'APROBADA', vigenteHasta: '2027-01-31T23:59:59Z' }),
    plantilla(1, { codigo: 'RECORDATORIO_DE_PAGO', evento: 'APORTE_PENDIENTE', canal: 'WHATSAPP', estadoAprobacion: 'RECHAZADA', activa: false }),
  ],
}
const ENVIOS = {
  items: [
    { envioId: 'e-1', notificacionId: 'n-1', proveedorId: 'p-1', proveedor: 'Correo sintético', versionPlantillaId: PENDIENTE.versionId, canal: 'CORREO', estado: 'ENTREGADO', orden: 1, intentos: 1, maxIntentos: 3, costo: '0.00', moneda: 'BOB', encoladoEn: '2026-12-24T14:00:00Z', enviadoEn: '2026-12-24T14:00:02Z', entregadoEn: '2026-12-24T14:00:09Z' },
    { envioId: 'e-2', notificacionId: 'n-2', proveedorId: 'p-2', proveedor: 'SMS sintético', versionPlantillaId: PENDIENTE.versionId, canal: 'SMS', estado: 'FALLIDO', orden: 1, intentos: 3, maxIntentos: 3, costo: '0.12', moneda: 'BOB', codigoError: 'NUMERO_INVALIDO', encoladoEn: '2026-12-24T13:00:00Z' },
  ],
}
const DETALLE = {
  plantillaId: PENDIENTE.plantillaId,
  codigo: PENDIENTE.codigo,
  canal: 'CORREO',
  versionId: PENDIENTE.versionId,
  version: 3,
  idioma: 'es-BO',
  asunto: 'Tu cuota vence pronto',
  cuerpo: 'Hola {{ nombre }}, tu cuota del grupo {{ grupo }} vence el {{ fecha }}.',
  variables: [{ nombre: 'nombre', tipo: 'string' }, { nombre: 'grupo', tipo: 'string' }, { nombre: 'fecha', tipo: 'date' }],
  estadoRevision: 'PENDIENTE',
  propuestaPorMi: false,
}
const PAGOS = [{ id: 'pp-1', codigo: 'BANCO_SINTETICO', nombre: 'Banco sintético', tipo: 'BANCO', activo: true, soportaWebhook: true, prioridad: 10 }]
const MENSAJERIA = [{ id: 'pm-1', codigo: 'CORREO_SINTETICO', nombre: 'Correo sintético', canales: 'CORREO', activo: true, prioridad: 10, saludPorcentaje: '100.00' }]

async function conDobles(page: Page): Promise<void> {
  const json = (cuerpo: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  const fin = (sufijo: string) => (u: URL) => u.pathname.endsWith(`/api/v1${sufijo}`)
  await page.route(fin('/notificaciones/estado'), (r) => r.fulfill(json(ESTADO)))
  await page.route(fin('/notificaciones/plantillas'), (r) => r.fulfill(json(PLANTILLAS)))
  await page.route(fin('/notificaciones/envios'), (r) => r.fulfill(json(ENVIOS)))
  await page.route(fin(`/notificaciones/plantillas/versiones/${PENDIENTE.versionId}`), (r) => r.fulfill(json(DETALLE)))
  await page.route(fin('/pagos/proveedores'), (r) => r.fulfill(json(PAGOS)))
  await page.route(fin('/notificaciones/proveedores'), (r) => r.fulfill(json(MENSAJERIA)))
  await page.route(fin('/tarifas/costos-de-proveedor'), (r) => r.fulfill(json([])))
}

function vigilarConsola(page: Page): string[] {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  return errores
}

async function recorrer(page: Page, nombre: string): Promise<void> {
  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) for (const tema of TEMAS) await capturar(page, 'l11', nombre, viewport, tema)
}

/**
 * A 1280 px y sin desplazar la tabla, la columna «Activa» se ve ENTERA: termina antes de la columna fija de acciones y dentro del
 * área visible. Es lo que H3.S4.M1 vio roto a 1280 px («Inactiv», cortada por el borde del desplazamiento).
 */
async function columnaActivaEntera(page: Page, viewport: Viewport): Promise<void> {
  const medida = await page.getByRole('table').first().evaluate((tabla) => {
    const caja = tabla.closest('.desplazable') as HTMLElement
    caja.scrollLeft = 0
    const ths = [...tabla.querySelectorAll('thead th')] as HTMLElement[]
    const activa = ths.find((th) => th.textContent?.trim() === 'Activa')?.getBoundingClientRect()
    const fija = ths.find((th) => th.classList.contains('fija'))?.getBoundingClientRect()
    const limite = Math.min(caja.getBoundingClientRect().right, fija?.left ?? Infinity)
    return activa ? { derecha: Math.round(activa.right), limite: Math.round(limite), anchos: ths.map((th) => `${th.textContent?.trim()}=${Math.round(th.getBoundingClientRect().left)}+${Math.round(th.getBoundingClientRect().width)}`).join(' | ') } : null
  })
  expect(medida, `${viewport}: existe la columna Activa`).not.toBeNull()
  expect(medida!.derecha, `${viewport}: «Activa» entera, sin desplazar (${medida!.anchos})`).toBeLessThanOrEqual(medida!.limite)
}

test.describe('L11 · Mensajería y alta de proveedor (doble declarado de notificaciones)', () => {
  test('mensajería: estado por canal, plantillas con revisión y envíos', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobles(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/configuracion/mensajeria')
    await expect(page.getByRole('heading', { name: 'Estado de la mensajería' })).toBeVisible()
    await expect(page.getByText('Sin configurar', { exact: true })).toBeVisible()
    await expect(page.getByRole('table').first().getByText('Pendiente de revisión')).toBeVisible()
    await expect(page.getByText('no disponible')).toHaveCount(0)
    await expect(page.getByRole('table').first().getByText('v3 · es-BO')).toBeVisible()
    for (const viewport of ['escritorio'] as const) {
      await page.setViewportSize(VIEWPORTS[viewport])
      await columnaActivaEntera(page, viewport)
    }
    await recorrer(page, 'plantillas')
    await page.getByRole('tab', { name: 'Envíos' }).click()
    await expect(page.getByRole('table', { name: 'Envíos' }).getByText('Correo sintético')).toBeVisible()
    await recorrer(page, 'envios')
    expect(errores, 'consola sin errores').toEqual([])
  })

  test('revisar: texto de la versión pendiente con aprobar y rechazar; foco atrapado y devuelto', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobles(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/configuracion/mensajeria')
    const disparador = page.getByRole('button', { name: 'Revisar' }).first()
    await disparador.click()
    const dialogo = page.getByRole('dialog', { name: 'Revisar AVISO_DE_CUOTA v3' })
    await expect(dialogo.getByText('Tu cuota vence pronto')).toBeVisible()
    await expect(dialogo.getByRole('button', { name: 'Aprobar versión' })).toBeVisible()
    await expect.poll(() => dialogo.evaluate((d) => d.contains(document.activeElement))).toBe(true)
    await recorrer(page, 'revisar')
    await page.keyboard.press('Escape')
    await expect(dialogo).toBeHidden()
    await expect(disparador).toBeFocused()
    expect(errores, 'consola sin errores').toEqual([])
  })

  test('nueva plantilla: formulario con etiquetas y ayudas', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobles(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/configuracion/mensajeria')
    await page.getByRole('button', { name: 'Nueva plantilla' }).click()
    const dialogo = page.getByRole('dialog', { name: 'Nueva plantilla' })
    await expect(dialogo.getByLabel('Código')).toBeVisible()
    await expect(dialogo.getByLabel('Cuerpo del mensaje')).toBeVisible()
    await recorrer(page, 'nueva-plantilla')
    expect(errores, 'consola sin errores').toEqual([])
  })

  test('alta de proveedor: diálogo desde Sistemas → Proveedores', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobles(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/sistemas/proveedores')
    await expect(page.getByRole('table').first().getByText('Correo sintético')).toBeVisible()
    await page.getByRole('button', { name: 'Dar de alta proveedor' }).click()
    const dialogo = page.getByRole('dialog', { name: 'Dar de alta un proveedor de mensajería' })
    await expect(dialogo.getByLabel('Nombre del secreto de credenciales')).toBeVisible()
    await recorrer(page, 'alta-proveedor')
    expect(errores, 'consola sin errores').toEqual([])
  })
})
