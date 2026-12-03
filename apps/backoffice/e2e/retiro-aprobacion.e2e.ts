import { expect, test, type Page } from '@playwright/test'
import { afirmarRed, vigilarRed, type Vigilancia } from './apoyo/red'
import { iniciarSesionDePrueba } from './apoyo/sesion-e2e'

/**
 * UX-P-01 · aprobación de un retiro por enlace directo · **UI contra DOBLE** (`page.route`, datos SINTÉTICOS): la orden se
 * lee de la bandeja del servidor (no del estado de navegación) y la decisión se confirma con el neto antes de enviarse.
 */
const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const ORDEN = U(1)
const d = (monto: string) => ({ monto, moneda: 'BOB' })
const FILA = { ordenRetiroId: ORDEN, cuentaBilleteraId: U(50), solicitadaPor: U(60), solicitado: d('1500.00'), costo: d('3.50'), neto: d('1496.50'), mfaVerificado: false, solicitadaEn: '2026-12-01T14:00:00Z', ventanaEnfriamientoHasta: '2026-12-02T14:00:00Z', puedeDecidir: true }
const CAPTURAS = '../../docs/trabajo/2026-12-01-ejec4-portal-ciclo/evidencia/capturas-ux-p-01'

async function capturar(page: Page, nombre: string): Promise<void> {
  for (const v of [{ n: '390', w: 390, h: 844 }, { n: '768', w: 768, h: 1024 }, { n: '1440', w: 1440, h: 900 }]) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.w, height: v.h })
      await page.emulateMedia({ colorScheme: tema })
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${CAPTURAS}/${nombre}-${v.n}-${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.emulateMedia({ colorScheme: 'light' })
}

type Pagina = { items: unknown[]; proximoFecha: string | null; proximoId: string | null }
const unaPagina = (items: unknown[]) => (): Pagina => ({ items, proximoFecha: null, proximoId: null })

async function abrir(page: Page, items: unknown[] | ((despuesDeId: string | null) => Pagina)): Promise<{ red: Vigilancia; aprobaciones: number }> {
  const pagina = typeof items === 'function' ? items : unaPagina(items)
  const estado = { red: vigilarRed(page), aprobaciones: 0 }
  await page.route(/\/billetera\/retiros(\?.*)?$/, (r) =>
    r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(pagina(new URL(r.request().url()).searchParams.get('despuesDeId'))) }),
  )
  await page.route(/\/billetera\/retiros\/[^/]+\/aprobacion$/, (r) => {
    estado.aprobaciones++
    return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ ordenRetiroId: ORDEN, estado: 'AUTORIZADA', aprobadaPor: 'e2e-operador' }) })
  })
  await iniciarSesionDePrueba(page, ['ver:operacion', 'RETIRO_APROBAR'], 'TESORERIA')
  await page.evaluate((ruta) => {
    history.pushState({}, '', ruta)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, `/operacion/retiros/${ORDEN}`)
  return estado
}

test('correcto: por enlace directo se ve lo que se decide y se confirma con el neto antes de registrar', async ({ page }) => {
  const estado = await abrir(page, [FILA])
  await expect(page.locator('ap-resumen-de-retiro').getByText('Bs 1.496,50')).toBeVisible()
  await expect(page.getByText('Sin segundo factor')).toBeVisible()
  await expect(page.getByText(U(60))).toBeVisible()
  await capturar(page, 'r1-detalle-del-servidor')
  await page.getByRole('radio', { name: 'Autorizar el retiro' }).check()
  await page.getByRole('button', { name: 'Registrar mi decisión' }).click()
  const dialogo = page.getByRole('dialog')
  await expect(dialogo).toContainText('Bs 1.496,50')
  expect(estado.aprobaciones).toBe(0)
  await capturar(page, 'r2-confirmacion')
  // R4-02 · cerrar con Escape no registra nada; recién la confirmación explícita hace el POST.
  await page.keyboard.press('Escape')
  await expect(dialogo).toHaveCount(0)
  expect(estado.aprobaciones).toBe(0)
  await page.getByRole('button', { name: 'Registrar mi decisión' }).click()
  await dialogo.getByRole('button', { name: 'Autorizar el retiro' }).click()
  await expect(page.getByText('Registrado: la orden quedó autorizada')).toBeVisible()
  expect(estado.aprobaciones).toBe(1)
  await afirmarRed(estado.red, [])
})

test('inválido: una orden que ya no está en revisión no se puede decidir', async ({ page }) => {
  const estado = await abrir(page, [])
  await expect(page.getByText('no está esperando una segunda firma')).toBeVisible()
  await page.getByRole('radio', { name: 'Autorizar el retiro' }).check()
  await page.getByRole('button', { name: 'Registrar mi decisión' }).click()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  expect(estado.aprobaciones).toBe(0)
  await capturar(page, 'r3-no-esta-en-revision')
  await afirmarRed(estado.red, [])
})

test('límite: la orden en la última página se encuentra siguiendo el cursor', async ({ page }) => {
  const otra = (n: number) => ({ ...FILA, ordenRetiroId: U(100 + n) })
  const estado = await abrir(page, (despuesDeId) => (despuesDeId ? { items: [FILA], proximoFecha: null, proximoId: null } : { items: [otra(1)], proximoFecha: '2026-12-01T13:00:00Z', proximoId: U(101) }))
  await expect(page.locator('ap-resumen-de-retiro').getByText('Bs 1.496,50')).toBeVisible()
  await afirmarRed(estado.red, [])
})

test('límite: una bandeja que no termina dentro del tope (10 páginas) no se da por inexistente: «no se pudo ubicar»', async ({ page }) => {
  const otra = (n: number) => ({ ...FILA, ordenRetiroId: U(100 + n) })
  // Cada página depende solo de su cursor (página k → la k+1): el tablero de inicio también pide la primera página al
  // aterrizar tras el ingreso, así que se cuenta por cursor, no por cantidad de pedidos.
  const cursores: (string | null)[] = []
  const pagina = (c: string | null) => (c ? Number(c.slice(-3)) - 100 : 0)
  const sinFin = await abrir(page, (c) => (cursores.push(c), { items: [otra(pagina(c) + 1)], proximoFecha: '2026-12-01T13:00:00Z', proximoId: U(101 + pagina(c)) }))
  await expect(page.getByText('No pudimos ubicar esta orden')).toBeVisible()
  await expect(page.getByText('no está esperando una segunda firma')).toHaveCount(0)
  // La pantalla recorrió las páginas 1..10 (cursores 101..109) y no pidió la 11 (cursor 110).
  expect(cursores.filter(Boolean)).toEqual([...Array(9).keys()].map((i) => U(101 + i)))
  await capturar(page, 'r4-no-se-pudo-ubicar')
  await afirmarRed(sinFin.red, [])
})
