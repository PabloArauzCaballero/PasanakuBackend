import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * CU-185 · prueba visual de Enlaces: lista, alta con un rechazo, ficha con QR y aprobación, y ficha sin dominio.
 * 3 viewports × 2 temas, con desborde y contraste medidos por `capturar`. **Las respuestas son un DOBLE DECLARADO**
 * (`page.route`, regla 65) con la forma de `publicidad.yaml` 2.1.0; la persistencia la prueba `CU185Test`. Datos sintéticos.
 */
const PERMISOS = ['ver:enlaces', 'ENLACES_GESTIONAR', 'ENLACES_APROBAR']
const ID = '00000000-0000-4000-8000-000000000185'
const OTRA = '00000000-0000-4000-8000-000000000002'

const enlace = (extra: Record<string, unknown> = {}) => ({
  enlaceId: ID, codigo: 'Kx7mPq2RtZ', nombre: 'Cartel de la feria de emprendedores', situacion: 'ACTIVO',
  destinoVigente: 'https://aportaya.example/feria-de-emprendedores-de-la-zona-sur', venceEn: '2027-02-01T04:00:00Z',
  urlCorta: 'https://ir.aportaya.example/e/Kx7mPq2RtZ', urlDelQr: 'https://ir.aportaya.example/q/Kx7mPq2RtZ',
  propuestaPendiente: null, version: 3, creadoPor: OTRA, creadoEn: '2026-12-01T12:00:00Z', actualizadoEn: '2026-12-02T12:00:00Z', ...extra,
})
const PROPUESTA = { propuestaId: '00000000-0000-4000-8000-000000000009', destino: 'https://feria.example/entradas?origen=cartel&sede=zona-sur', anfitrion: 'feria.example', motivo: 'La feria cambió de página', propuestaPor: OTRA, propuestaEn: '2026-12-20T15:00:00Z', laPropuseYo: false }
const LISTA = [
  enlace({ propuestaPendiente: PROPUESTA }),
  enlace({ enlaceId: ID.replace('185', '186'), nombre: 'Volante de fin de año', situacion: 'PAUSADO' }),
  enlace({ enlaceId: ID.replace('185', '187'), nombre: 'Mensaje de bienvenida', situacion: 'SIN_DESTINO', destinoVigente: null, propuestaPendiente: PROPUESTA }),
  enlace({ enlaceId: ID.replace('185', '188'), nombre: 'Promo de octubre', situacion: 'VENCIDO' }),
]
const HISTORIAL = [
  { cambioId: 'c-3', accion: 'DESTINO_PROPUESTO', antes: enlace().destinoVigente, despues: PROPUESTA.destino, motivo: PROPUESTA.motivo, hechoPor: OTRA, hechoEn: '2026-12-20T15:00:00Z' },
  { cambioId: 'c-2', accion: 'PAUSADO', antes: 'ACTIVO', despues: 'PAUSADO', motivo: 'Revisión del cartel', hechoPor: OTRA, hechoEn: '2026-12-10T15:00:00Z' },
  { cambioId: 'c-1', accion: 'CREADO', antes: null, despues: enlace().nombre, motivo: null, hechoPor: OTRA, hechoEn: '2026-12-01T12:00:00Z' },
]

async function conDobles(page: Page, ficha = enlace({ propuestaPendiente: PROPUESTA }), lista: unknown[] = LISTA): Promise<void> {
  const json = (cuerpo: unknown, status = 200) => ({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  const fin = (sufijo: string) => (u: URL) => u.pathname.endsWith(`/api/v1${sufijo}`)
  await page.route(fin('/enlaces'), (r) =>
    r.fulfill(r.request().method() === 'POST' ? json({ codigo: 'AP-CU185-01', mensaje: 'x', detalle: { razon: 'NO_ES_HTTPS' }, trazaId: 't' }, 422) : json({ items: lista, proximoFecha: null, proximoId: null })),
  )
  await page.route(fin(`/enlaces/${ID}`), (r) => r.fulfill(json(ficha)))
  await page.route(fin(`/enlaces/${ID}/historial`), (r) => r.fulfill(json({ items: HISTORIAL, proximoFecha: null, proximoId: null })))
  await page.route(fin('/usuarios-internos/nombres'), (r) => r.fulfill(json([{ usuarioId: OTRA, nombre: 'Operadora Sintética' }])))
}

function vigilarConsola(page: Page): string[] {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error' && !m.text().includes('422')) errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  return errores
}

async function recorrer(page: Page, nombre: string): Promise<void> {
  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) for (const tema of TEMAS) await capturar(page, 'cu185', nombre, viewport, tema)
}

test.describe('CU-185 · Enlaces cortos (doble declarado de publicidad)', () => {
  test('lista y alta con el rechazo al lado del campo', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobles(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, 'OPERADOR', '/enlaces')
    await expect(page.getByText('Volante de fin de año').first()).toBeVisible()
    await recorrer(page, 'lista')
    await page.getByRole('button', { name: 'Nuevo enlace' }).click()
    await page.getByLabel('Nombre', { exact: true }).fill('Cartel nuevo')
    await page.getByLabel('A dónde lleva').fill('http://aportaya.example')
    await page.getByRole('button', { name: 'Crear enlace' }).click()
    await expect(page.getByText('Tiene que empezar con https://')).toBeVisible()
    await recorrer(page, 'alta-rechazada')
    expect(errores).toEqual([])
  })

  test('ficha: QR para imprimir, destino por aprobar e historial', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobles(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, 'OPERADOR', `/enlaces/${ID}`)
    await expect(page.getByRole('img', { name: /No sirve para pagar/ })).toBeVisible()
    await expect(page.getByText('Operadora Sintética').first()).toBeVisible()
    await recorrer(page, 'ficha')
    const descarga = page.waitForEvent('download')
    await page.getByRole('button', { name: 'Descargar imagen (PNG)' }).click()
    expect((await descarga).suggestedFilename()).toBe('qr-Kx7mPq2RtZ.png')
    await page.getByRole('button', { name: 'Aprobar destino' }).first().click()
    await recorrer(page, 'aprobar')
    expect(errores).toEqual([])
  })

  test('sin dominio configurado: lo dice y no ofrece un QR', async ({ page }) => {
    await conDobles(page, enlace({ urlCorta: null, urlDelQr: null }))
    await abrirSesionDePruebaYNavegar(page, PERMISOS, 'OPERADOR', `/enlaces/${ID}`)
    await expect(page.getByText('Falta configurar el dominio')).toBeVisible()
    await expect(page.getByRole('img', { name: /No sirve para pagar/ })).toHaveCount(0)
    await recorrer(page, 'sin-dominio')
  })

  test('lista vacía orienta', async ({ page }) => {
    await conDobles(page, enlace(), [])
    await abrirSesionDePruebaYNavegar(page, PERMISOS, 'OPERADOR', '/enlaces')
    await expect(page.getByText('Todavía no hay enlaces.')).toBeVisible()
    await recorrer(page, 'vacia')
  })
})
