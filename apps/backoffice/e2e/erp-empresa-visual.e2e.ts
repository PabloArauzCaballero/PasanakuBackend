import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Las cinco pantallas de la plata de la empresa, en 3 anchos × 2 temas. **Backend simulado, declarado**: datos SINTÉTICOS con
 * la forma de los contratos. El comportamiento lo prueban las suites de `erp`.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const PERMISOS = ['CONTABILIDAD_ERP_REPORTES', 'CONTABILIDAD_ERP_EXTRACTO', 'CONTABILIDAD_ERP_RENDIR_GASTOS', 'CONTABILIDAD_ERP_APROBAR_GASTOS', 'CONTABILIDAD_ERP_CONTRATOS', 'CONTABILIDAD_ERP_COMPRAS']
const renglon = (n: number, clase: string, monto: string, estado = 'VIGENTE') => ({ documentoId: `d-${n}`, clase, fecha: '2026-12-03', numero: `F-${n}`, contraparte: 'Proveedor de ensayo', documentoDeLaContraparte: '100200', importe: bob(monto), estado })
const EXTRACTO = { extractoId: 'e-1', moneda: 'BOB', desde: '2026-12-01', hasta: '2026-12-10', lineas: 1, cargadoEn: '2026-12-11T10:00:00Z' }

type Ruta = [RegExp, unknown]
const PANTALLAS: { nombre: string; url: string; espera: RegExp; rutas: Ruta[]; abrir?: RegExp }[] = [
  { nombre: 'libros', url: '/contabilidad/libros', espera: /Faltan 3 venta/, rutas: [[/erp\/libros/, { renglones: [renglon(1, 'FACTURA_DE_PROVEEDOR', '1240.50'), renglon(2, 'NOTA_DE_CREDITO', '-40.00'), renglon(3, 'FACTURA_DE_PROVEEDOR', '80.00', 'ANULADA')], truncado: false, ventasSinFecha: 3 }]] },
  { nombre: 'banco', url: '/contabilidad/banco', espera: /Sin coincidencia/, abrir: /2026-12-01/, rutas: [[/extractos\/e-1\/cruce/, { saldoInicialSegunMayor: bob('1000.00'), saldoFinalSegunMayor: bob('900.00'), movimientosSinLinea: [], lineas: [{ orden: 1, fecha: '2026-12-10', descripcion: 'Alquiler de la oficina', sentido: 'EGRESO', importe: bob('100.00'), situacion: 'NINGUNA', propuestas: [] }] }], [/banco\/extractos(\?|$)/, { items: [EXTRACTO] }]] },
  { nombre: 'flujo', url: '/contabilidad/flujo-de-caja', espera: /BOB -100\.00/, rutas: [[/erp\/flujo-de-caja/, { fecha: '2026-12-15', saldoHoySegunMayor: bob('1000.00'), vencidoPorCobrar: bob('100.00'), vencidoPorPagar: bob('0.00'), realizado: [{ mes: '2026-12', ingresos: bob('500.00'), egresos: bob('200.00') }], previsto: [{ mes: '2026-12', porCobrar: bob('0.00'), porPagar: bob('1100.00'), saldoProyectado: bob('-100.00') }] }]] },
  { nombre: 'rendiciones', url: '/contabilidad/rendiciones', espera: /Radio Taxi/, rutas: [[/erp\/rendiciones/, { items: [{ rendicionId: 'r-1', motivo: 'Visita a un proveedor', total: bob('12.50'), registradaEn: '2026-12-20T12:00:00Z', rendidaPorLaSesion: false, estado: 'PENDIENTE', gastos: [{ fecha: '2026-12-10', emisor: 'Radio Taxi', descripcion: 'Taxi', numeroComprobante: 'C-1', monto: '12.50' }] }] }]] },
  { nombre: 'contratos', url: '/contabilidad/contratos', espera: /solo los primeros/, rutas: [[/erp\/contratos/, { diasDeAviso: 30, truncado: true, items: [{ contratoId: 'c-1', terceroId: 't-1', proveedor: 'Proveedor de ensayo', numero: 'N-1', objeto: 'Alojamiento de servidores', fechaInicio: '2026-01-01', fechaFin: '2026-12-30', monto: bob('350.00'), situacion: 'POR_VENCER', diasParaVencer: 10 }] }], [/erp\/proveedores/, { items: [] }]] },
]

async function abrir(page: Page, url: string, rutas: Ruta[], v: { width: number; height: number }, tema: 'light' | 'dark'): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    // La consulta del correo de la sesión no tiene doble y su 404 no es de estas pantallas.
    if (m.type() === 'error' && !m.location().url.endsWith('/sesion/correo')) errores.push(m.text())
  })
  await page.route((u) => u.pathname.startsWith('/api/') && rutas.some(([p]) => p.test(u.href)), (r) =>
    r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(rutas.find(([p]) => p.test(r.request().url()))![1]) }))
  await page.setViewportSize(v)
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, url)
  return errores
}

for (const p of PANTALLAS) {
  for (const v of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`${p.nombre} — ${v.nombre} × ${tema}`, async ({ page }) => {
        const errores = await abrir(page, p.url, p.rutas, v, tema)
        if (p.abrir) await page.getByRole('button', { name: p.abrir }).click()
        await expect(page.getByText(p.espera).first()).toBeVisible()
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `${process.env['CAPTURAS_DIR'] ?? '../../.playwright/backoffice/visual/erp-empresa'}/${p.nombre}.${v.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores').toEqual([])
      })
    }
  }
}
