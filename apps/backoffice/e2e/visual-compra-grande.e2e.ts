import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-103 y CU-211 · segunda aprobación y su tope, 3 viewports × 2 temas y sus estados. Red simulada declarada (regla 80.3.10). */
const VIEWPORTS = [{ nombre: 'movil', width: 390, height: 844 }, { nombre: 'tablet', width: 768, height: 1024 }, { nombre: 'escritorio', width: 1440, height: 900 }] as const
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const factura = (n: number, extra: object) => ({ facturaProveedorId: `f-${n}`, numeroFactura: `F-000${n}`, terceroComercialId: 't-1', terceroRazonSocial: 'Servicios del Altiplano Sintético SA', ordenCompraId: 'o-1', fechaEmision: '2026-12-02', fechaVencimiento: '2099-01-02', estado: 'REGISTRADA', monto: bob('6240.50'), montoPagado: bob('0.00'), saldoPendiente: bob('6240.50'), aprobadaPorLaSesion: false, asientoContableId: null, ...extra })
const tope = (n: number, extra: object) => ({ topeId: `t-${n}`, monto: '5000.00', vigenteDesde: '2026-12-25', estado: 'CONFIRMADO', motivo: 'Importe inicial acordado con Contabilidad', propuestoEn: '2026-12-25T14:00:00Z', propuestoPorLaSesion: false, ...extra })

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`compra grande ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      let topes: 'datos' | 'sin' | 'nunca' | 'error' = 'datos'
      await page.route('**/erp/ordenes-de-compra?**', (r) => r.fulfill({ json: { items: [] } }))
      await page.route('**/erp/facturas-de-proveedor?**', (r) => r.fulfill({ json: { items: [factura(1, { esperaSegundaAprobacion: true }), factura(2, { esperaSegundaAprobacion: true, aprobadaPorLaSesion: true }), factura(3, { monto: bob('3000.00'), saldoPendiente: bob('3000.00'), compraPartida: bob('5400.00') })] } }))
      await page.route('**/erp/topes-de-compra', (r) => {
        if (topes === 'nunca') return
        if (topes === 'error') return r.fulfill({ status: 500, json: {} })
        return r.fulfill({ json: topes === 'sin' ? { vigente: null, moneda: 'BOB', ultimos: [] } : { vigente: '5000.00', moneda: 'BOB', ultimos: [tope(2, { monto: '8000.00', estado: 'PENDIENTE', motivo: 'Las compras de todos los meses pasan de cinco mil', cancelaTopeId: tope(3, {}).topeId }), tope(3, { monto: '9000.00', estado: 'PROGRAMADO', cancelaTopeId: tope(4, {}).topeId, vigenteDesde: '2099-01-15', motivo: 'Sube con el presupuesto nuevo' }), tope(4, { monto: '7000.00', estado: 'CANCELADO', vigenteDesde: '2099-01-10', motivo: 'Aumento gradual' }), tope(1, {})] } })
      })
      // Los permisos juntos no los tiene nadie: acá, solo para ver todas las acciones en una captura.
      await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE'])
      const mirar = async (nombre: string, fullPage = true) => {
        await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/grande-${nombre}.${v.nombre}.${tema}.png`, fullPage, animations: 'disabled' })
      }
      const abrirTope = async (que: typeof topes) => {
        topes = que
        await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
        await page.getByRole('tab', { name: 'Compras grandes' }).click()
      }
      await navegarSinRecargar(page, '/contabilidad/compras')
      await page.getByRole('tab', { name: 'Facturas de proveedor' }).click()
      await expect(page.getByRole('button', { name: 'Aprobar la factura F-0001, segunda aprobación' })).toBeVisible()
      expect(await page.locator('.desplazable').evaluate((m) => m.scrollWidth - m.clientWidth), 'las acciones no tapan columnas').toBeLessThanOrEqual(0)
      await mirar('facturas')
      await abrirTope('datos')
      await expect(page.getByText('Desde Bs 5.000,00')).toBeVisible()
      await mirar('tope')
      await page.getByRole('button', { name: 'Proponer otro importe' }).count().then((n) => expect(n, 'con uno pendiente no se propone otro').toBe(0))
      await abrirTope('sin')
      await expect(page.getByText('No hay un importe fijado')).toBeVisible()
      await mirar('sin-tope')
      await page.getByRole('button', { name: 'Fijar un importe' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Proponer', exact: true }).click()
      await expect(page.getByText('Escribí por qué se cambia.')).toBeVisible()
      await mirar('proponer', false)
      await page.getByRole('dialog').getByRole('button', { name: 'Cancelar' }).click()
      await abrirTope('nunca')
      await mirar('cargando')
      expect(errores).toEqual([])
      await abrirTope('error')
      await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
      await mirar('error')
    })
  }
}
