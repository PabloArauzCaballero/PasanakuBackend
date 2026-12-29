import { expect, test, type Page } from '@playwright/test'
import { readFileSync } from 'node:fs'
import path from 'node:path'

/**
 * Condiciones 145 y 146 · `/tarifas` nunca muestra un costo que no salió del tarifario.
 *
 * La respuesta del gateway está SIMULADA en el navegador: prueba la pantalla, no la integración con `servicios/tarifas` (esa
 * la prueba `CU30SimulacionPublicaTest` del lado del servidor). Las capturas (3 tamaños × 2 temas) se guardan solo si se indica
 * `CAPTURAS_DIR`.
 */
const VIEWPORTS = { movil: { width: 360, height: 740 }, tablet: { width: 768, height: 1024 }, escritorio: { width: 1280, height: 900 } }
const AXE = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8')
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const simulacion = (comision: string, impuesto: string, total: string) => ({
  hecho: 'RECARGA_ACREDITADA', monto: bob('5000.00'), montoComision: bob(comision), montoImpuesto: bob(impuesto), montoTotal: bob(total),
  desglose: [{ concepto: 'Comisión por carga de saldo', detalle: 'sobre el monto cargado', monto: bob(total) }],
})
const COSTO = '**/comisiones/costo?*'

async function abrir(page: Page): Promise<void> {
  await page.goto('/tarifas')
  // El servidor ya manda el formulario; el primer clic lo hidrata y entonces Angular retira `jsaction`.
  await page.getByLabel(/^Monto/).click()
  await expect(page.getByLabel(/^Monto/)).not.toHaveAttribute('jsaction', /./)
}

async function pedir(page: Page, operacion: string, monto: string): Promise<void> {
  await page.getByLabel('Qué vas a hacer').selectOption({ label: operacion })
  await page.getByLabel(/^Monto/).fill(monto)
  await page.getByRole('button', { name: 'Calcular el costo' }).click()
}

async function revisar(page: Page, nombre: string): Promise<void> {
  await page.evaluate(AXE)
  for (const [vp, tamano] of Object.entries(VIEWPORTS)) {
    for (const tema of ['light', 'dark']) {
      await page.setViewportSize(tamano)
      await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), tema)
      await page.addStyleTag({ content: '*,*::before,*::after{transition:none !important;animation:none !important}' })
      const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(desborde, `${nombre} ${vp} ${tema}: sin desplazamiento horizontal`).toBeLessThanOrEqual(0)
      const violaciones = await page.evaluate(async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        const r = await (window as any).axe.run('ap-simulador-de-costos')
        return r.violations.map((v: { id: string }) => v.id)
      })
      expect(violaciones, `${nombre} ${vp} ${tema}`).toEqual([])
      const carpeta = process.env['CAPTURAS_DIR']
      if (carpeta) await page.screenshot({ path: path.join(carpeta, `tarifas-${nombre}-${vp}-${tema}.png`), fullPage: true })
    }
  }
}

test.describe('simulador de costos', () => {
  const fallas: string[] = []
  test.beforeEach(({ page }) => {
    fallas.length = 0
    page.on('pageerror', (e) => fallas.push(e.message))
  })
  test.afterEach(() => expect(fallas).toEqual([]))

  test('pregunta por el hecho del tarifario y muestra el costo que contestó', async ({ page }) => {
    await page.route(COSTO, (r) => r.fulfill({ json: simulacion('13.27', '1.73', '15.00') }))
    await abrir(page)
    await revisar(page, 'vacio')
    const pedido = page.waitForRequest(COSTO)
    await pedir(page, 'Cargar saldo', '5000')
    const enviado = await pedido
    expect(enviado.method()).toBe('GET')
    expect(Object.fromEntries(new URL(enviado.url()).searchParams)).toEqual({ hecho: 'RECARGA_ACREDITADA', monto: '5000.00', moneda: 'BOB' })
    await expect(page.getByText('Bs 15.00 en total')).toBeVisible()
    await revisar(page, 'con-costo')
  })

  test('cargando: se anuncia y el botón queda bloqueado', async ({ page }) => {
    await page.route(COSTO, () => undefined)
    await abrir(page)
    await pedir(page, 'Cargar saldo', '5000')
    await expect(page.getByRole('status', { name: 'Calculando el costo' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Calcular el costo' })).toBeDisabled()
    await revisar(page, 'cargando')
  })

  test('sin costo: solo cuando el tarifario contestó cero', async ({ page }) => {
    await page.route(COSTO, (r) => r.fulfill({ json: { ...simulacion('0.00', '0.00', '0.00'), desglose: [] } }))
    await abrir(page)
    await pedir(page, 'Retirar saldo', '100')
    await expect(page.getByText('Retirar saldo no tiene costo')).toBeVisible()
    await revisar(page, 'sin-costo')
  })

  for (const [caso, status] of [['muchos-pedidos', 429], ['sin-tarifa', 422], ['caido', 503]] as const) {
    test(`${caso}: dice que no pudo y nunca que es gratis`, async ({ page }) => {
      await page.route(COSTO, (r) => r.fulfill({ status, json: {} }))
      await abrir(page)
      await pedir(page, 'Retirar saldo', '100')
      await expect(page.getByRole('alert')).toContainText('No pudimos calcularlo ahora')
      await expect(page.locator('ap-simulador-de-costos')).not.toContainText(/no tiene comisión|no tiene costo con|gratis/i)
      if (caso === 'caido') await revisar(page, 'no-pudimos')
    })
  }

  test('monto inválido: el error queda junto al campo', async ({ page }) => {
    await abrir(page)
    await pedir(page, 'Cargar saldo', '1.500,00')
    await expect(page.getByLabel('Monto a cargar (Bs)')).toHaveAccessibleDescription(/mayor que cero/)
    await expect(page.getByLabel('Monto a cargar (Bs)')).toHaveValue('1.500,00')
    await revisar(page, 'monto-invalido')
  })
})
