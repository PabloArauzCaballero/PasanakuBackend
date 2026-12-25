import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-212 · los archivos de una factura, 3 viewports × 2 temas y sus cuatro estados. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const FACTURA = { facturaProveedorId: 'f-1', numeroFactura: 'F-0001', terceroComercialId: 't-1', terceroRazonSocial: 'Imprenta Sintética SRL', ordenCompraId: null, fechaEmision: '2026-12-01', fechaVencimiento: '2099-01-31', estado: 'APROBADA', monto: bob('1250.50'), montoPagado: bob('0.00'), saldoPendiente: bob('1250.50'), aprobadaPorLaSesion: false, asientoContableId: 'a-1' }
const ARCHIVOS = [{ archivoId: 'x-1', tipoContenido: 'application/pdf', tamanoBytes: 3565158, subidoEn: '2026-12-18T15:10:00Z' }, { archivoId: 'x-2', tipoContenido: 'image/jpeg', tamanoBytes: 840000, subidoEn: '2026-12-19T13:00:00Z' }]

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`archivos de factura ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      let como: 'datos' | 'vacio' | 'nunca' | 'error' = 'datos'
      let subidas = 0
      await page.route('**/erp/ordenes-de-compra?**', (r) => r.fulfill({ json: { items: [] } }))
      await page.route('**/erp/facturas-de-proveedor?**', (r) => r.fulfill({ json: { items: [FACTURA] } }))
      await page.route('**/facturas-de-proveedor/f-1/archivos', (r) => {
        if (r.request().method() === 'POST') { subidas++; return r.fulfill({ status: 201, json: { items: ARCHIVOS } }) }
        if (como === 'nunca') return
        if (como === 'error') return r.fulfill({ status: 503, json: { codigo: 'AP-SYS-01', mensaje: 'interno', trazaId: 't' } })
        return r.fulfill({ json: { items: como === 'vacio' ? [] : ARCHIVOS } })
      })
      await page.route('**/facturas-de-proveedor/f-1/archivos/x-1', (r) => r.fulfill({ body: '%PDF-1.7 sintetico', contentType: 'application/pdf' }))
      const foto = async (nombre: string, fullPage = false) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/archivos-${nombre}.${v.nombre}.${tema}.png`, fullPage, animations: 'disabled' })
      }
      await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'])
      await navegarSinRecargar(page, '/contabilidad/compras')
      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      const abrir = async (que: typeof como) => {
        como = que
        await page.getByRole('button', { name: 'Archivos Factura F-0001' }).click()
      }
      const cerrar = async () => {
        await page.keyboard.press('Escape')
        await expect(page.getByRole('dialog')).toHaveCount(0)
      }
      await expect(page.getByRole('button', { name: 'Archivos Factura F-0001' })).toBeVisible()
      expect(await page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth), 'las acciones no tapan columnas').toBeLessThanOrEqual(0)
      await foto('tabla', true)

      await abrir('vacio')
      await expect(page.getByText('Todavía no tiene archivos')).toBeVisible()
      await foto('vacio')
      await page.getByLabel('Archivo de la factura', { exact: true }).setInputFiles({ name: 'pesado.pdf', mimeType: 'application/pdf', buffer: Buffer.alloc(8 * 1024 * 1024 + 1) })
      await expect(page.getByText('Pesa más de 8 MB')).toBeVisible()
      await foto('pesado')
      await page.getByLabel('Archivo de la factura', { exact: true }).setInputFiles({ name: 'factura.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.7') })
      como = 'datos'
      await page.getByRole('button', { name: 'Subir el archivo' }).click()
      await expect(page.getByText('El archivo quedó guardado.')).toBeVisible()
      expect(subidas).toBe(1)
      await expect(page.getByText('PDF · 3,4 MB')).toBeVisible()
      await foto('datos')
      const bajada = page.waitForEvent('download')
      await page.getByRole('button', { name: 'Descargar el archivo 1' }).click()
      expect((await bajada).suggestedFilename()).toBe('factura-F-0001-1.pdf')
      await cerrar()

      await abrir('nunca')
      await expect(page.getByRole('status', { name: 'Cargando los archivos' })).toBeVisible()
      await expect(page.getByRole('button', { name: 'Subir el archivo' })).toHaveCount(0)
      await foto('cargando')
      await cerrar()
      expect(errores, 'consola sin errores').toEqual([])

      await abrir('error')
      await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
      await expect(page.getByText('interno', { exact: true })).toHaveCount(0)
      await foto('error')
    })
  }
}
