import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-10 · prueba visual de la bandeja de recargas y de su ficha, en 3 viewports × 2 temas y sus estados (datos, vacío,
 * error; en la ficha, además, «no existe»). **Backend simulado, declarado**: las respuestas salen de `page.route` con
 * datos SINTÉTICOS con la forma de `PaginaRecargas` y `VistaDeRecargaOperada` (nucleo-financiero.yaml 1.12.0). Prueba
 * diseño, estados y consola; no el comportamiento del servicio (eso lo prueba `CU10BandejaDeRecargasTest`).
 * Capturas en `.playwright/backoffice/visual/recargas/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const

const ID = 'aaaaaaaa-0000-4000-8000-000000000001'
const ORDEN = {
  ordenRecargaId: ID,
  cuentaBilleteraId: 'aaaaaaaa-0000-4000-8000-000000000002',
  estado: 'PENDIENTE',
  medio: 'QR',
  bruto: { monto: '500.00', moneda: 'BOB' },
  acreditara: { monto: '495.00', moneda: 'BOB' },
  solicitadaEn: '2026-12-08T12:00:00Z',
  expiraEn: '2026-12-08T12:30:00Z',
  acreditadaEn: null,
}
const ACREDITADA = { ...ORDEN, ordenRecargaId: 'bbbbbbbb-0000-4000-8000-000000000001', estado: 'ACREDITADA', acreditadaEn: '2026-12-08T12:05:00Z' }
const PAGINA = { items: [ORDEN, ACREDITADA], proximoFecha: null, proximoId: null }
const FICHA = { orden: ORDEN, asientoContableId: null, discrepancias: [{ tipo: 'MONTO_DISTINTO', detectadaEn: '2026-12-08T12:10:00Z' }] }
const FICHA_ACREDITADA = { orden: ACREDITADA, asientoContableId: 'cccccccc-0000-4000-8000-000000000003', discrepancias: [] }
const CRUDO = { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-visual' }

const BANDEJA = [
  { nombre: 'datos', status: 200, cuerpo: PAGINA, espera: /Bs\s*495/ },
  { nombre: 'vacio', status: 200, cuerpo: { items: [], proximoFecha: null, proximoId: null }, espera: /Todavía no hay recargas/ },
  { nombre: 'error', status: 500, cuerpo: CRUDO, espera: /no se pudo cargar la información/ },
] as const
const FICHAS = [
  { nombre: 'ficha-datos', status: 200, cuerpo: FICHA, espera: /El banco informa un importe distinto/ },
  { nombre: 'ficha-acreditada', status: 200, cuerpo: FICHA_ACREDITADA, espera: /Enlazado/ },
  { nombre: 'ficha-no-existe', status: 404, cuerpo: { codigo: 'AP-CU10-09', mensaje: 'x', trazaId: 't' }, espera: /No encontramos esa recarga/ },
  { nombre: 'ficha-error', status: 500, cuerpo: CRUDO, espera: /No pudimos cargar la recarga/ },
] as const

async function responder(page: Page, patron: RegExp, status: number, cuerpo: unknown): Promise<void> {
  await page.route(patron, (ruta) => ruta.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))
}

async function probar(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], url: string, titulo: RegExp, espera: RegExp, captura: string): Promise<void> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/40[34]|500/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, ['RECARGA_VER'])
  await navegarSinRecargar(page, url)
  await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible()
  await expect(page.getByText(espera).first()).toBeVisible()
  await page.screenshot({ path: `../../.playwright/backoffice/visual/recargas/${captura}.${viewport.nombre}.${tema}.png`, fullPage: true })
  expect(errores, 'consola sin errores inesperados').toEqual([])
}

for (const estado of BANDEJA) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`recargas ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        await responder(page, /\/billetera\/recargas(\?|$)/, estado.status, estado.cuerpo)
        await probar(page, viewport, tema, '/operacion/recargas', /Recargas de saldo/, estado.espera, estado.nombre)
      })
    }
  }
}

for (const estado of FICHAS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`recargas ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        await responder(page, /\/billetera\/recargas\/[^/]+\/operacion/, estado.status, estado.cuerpo)
        await probar(page, viewport, tema, `/operacion/recargas/${ID}`, /Recarga de saldo/, estado.espera, estado.nombre)
      })
    }
  }
}
