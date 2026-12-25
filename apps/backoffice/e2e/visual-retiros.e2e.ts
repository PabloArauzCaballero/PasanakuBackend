import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-11 · prueba visual de la bandeja de retiros en 3 viewports × 2 temas y sus estados (datos, vacío, error). **Backend
 * simulado, declarado**: las respuestas salen de `page.route` con datos SINTÉTICOS con la forma de `PaginaRetiros`
 * (nucleo-financiero.yaml 3.4.0). El comportamiento del servicio lo prueba `CU11BandejaDeRetirosTest`.
 * Capturas en `.playwright/backoffice/visual/retiros/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const

const VIEJO = {
  ordenRetiroId: 'aaaaaaaa-0000-4000-8000-000000000001',
  cuentaBilleteraId: 'aaaaaaaa-0000-4000-8000-000000000002',
  estado: 'EN_PROCESO',
  solicitado: { monto: '1500.00', moneda: 'BOB' },
  costo: { monto: '5.00', moneda: 'BOB' },
  neto: { monto: '1495.00', moneda: 'BOB' },
  alerta: 'MONTO_ALTO',
  solicitadaEn: '2026-12-24T12:00:00Z',
  trabado: true,
}
const NUEVO = { ...VIEJO, ordenRetiroId: 'bbbbbbbb-0000-4000-8000-000000000001', estado: 'AUTORIZADA', alerta: undefined, solicitadaEn: '2026-12-25T11:58:00Z', trabado: false }
const VACIA = { items: [], trabados: 0, proximoFecha: null, proximoId: null }

const BANDEJA = [
  { nombre: 'datos', status: 200, cuerpo: { ...VACIA, items: [VIEJO, NUEVO], trabados: 1 }, espera: /Hay 1 retiro que lleva más tiempo/ },
  { nombre: 'vacio', status: 200, cuerpo: VACIA, espera: /No hay retiros en curso/ },
  { nombre: 'error', status: 500, cuerpo: { codigo: 'AP-GW-500', mensaje: 'crudo del backend', trazaId: 'traza-visual' }, espera: /no se pudo cargar la información/ },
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
  await iniciarSesionDePrueba(page, ['RETIRO_VER'])
  await navegarSinRecargar(page, url)
  await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible()
  await expect(page.getByText(espera).first()).toBeVisible()
  await page.screenshot({ path: `../../.playwright/backoffice/visual/retiros/${captura}.${viewport.nombre}.${tema}.png`, fullPage: true })
  expect(errores, 'consola sin errores inesperados').toEqual([])
}

for (const estado of BANDEJA) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`retiros ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        await responder(page, /\/billetera\/retiros(\?|$)/, estado.status, estado.cuerpo)
        await probar(page, viewport, tema, '/operacion/retiros', /Retiros de saldo/, estado.espera, estado.nombre)
      })
    }
  }
}
