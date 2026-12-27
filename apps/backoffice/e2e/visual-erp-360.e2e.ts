import { expect, test, type Page } from '@playwright/test'
import { permisosDeCargo } from './apoyo/cargos'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Condición 202 · toda pantalla del ERP a 360 px, en los dos temas y con sus cuatro estados: nada desborda y ningún texto queda
 * cortado, con nombres largos e importes grandes. Red simulada declarada (regla 80.3.10). Datos sintéticos.
 */
const id = (n: number) => `e1400000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const LARGO = 'Servicios Generales de Limpieza, Seguridad y Mantenimiento del Altiplano Sintético SA'
const GRANDE = bob('1234567.89')
const CERO = bob('0.00')
const mes = (n: number, estado: string, extra: object = {}) => ({ periodoId: id(n), mes: n, estado, fechaInicio: `2026-0${n}-01`, fechaFin: `2026-0${n}-28`, cerradoEn: null, totalDebe: null, totalHaber: null, ...extra })
const VIGENTE = { ...mes(3, 'ABIERTO'), ejercicioId: id(90), anio: 2026 }
const factura = (n: number, extra: object) => ({ facturaProveedorId: id(n), numeroFactura: `FAC-2026-000${n}`, terceroComercialId: id(1), terceroRazonSocial: LARGO, ordenCompraId: null, fechaEmision: '2026-12-01', fechaVencimiento: '2026-12-05', estado: 'APROBADA', monto: GRANDE, montoPagado: CERO, saldoPendiente: GRANDE, aprobadaPorLaSesion: false, asientoContableId: null, sinAsignar: true, ...extra })
const cuenta = (n: number, extra: object) => ({ cuentaPorCobrarId: id(n), origenTipo: 'FACTURA_PUBLICIDAD', origenId: id(9), terceroComercialId: id(1), terceroRazonSocial: LARGO, fechaVencimiento: '2026-12-05', estado: 'PENDIENTE', monto: GRANDE, cobrado: CERO, saldoPendiente: GRANDE, sinAsentar: 1, ...extra })
const activo = (n: number, estado: string) => ({ activoFijoId: id(n), codigo: `AF-2026-000${n}`, descripcion: 'Servidor de respaldo con unidad de alimentación ininterrumpida y gabinete', categoriaNombre: 'Equipos de computación y comunicaciones', vidaUtilMeses: 48, fechaAdquisicion: '2026-01-15', estado, costoAdquisicion: GRANDE, valorResidual: bob('1.00'), depreciacionAcumulada: bob('234567.89'), valorEnLibros: bob('1000000.00') })

type Pantalla = { nombre: string; permisos: string[]; ruta: string; pestana?: string; url: string; items: object[]; extra?: object; visible: string | RegExp }
const COMPRAS = { permisos: ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR'], ruta: '/contabilidad/compras' }
const PANTALLAS: Pantalla[] = [
  { ...COMPRAS, nombre: 'proveedores', pestana: 'Proveedores', url: '**/erp/proveedores?**', visible: LARGO, items: [{ terceroId: id(1), razonSocial: LARGO, documentoFinal: '304', estado: 'ACTIVO', sinAutor: false, creadoEn: '2026-12-20T14:00:00Z' }, { terceroId: id(2), razonSocial: 'Imprenta Sintética SRL', documentoFinal: null, estado: 'BLOQUEADO', sinAutor: true, creadoEn: '2026-12-10T14:00:00Z' }] },
  { ...COMPRAS, nombre: 'ordenes', pestana: 'Órdenes de compra', url: '**/erp/ordenes-de-compra?**', visible: 'OC-2026-0001', items: [1, 2].map((n) => ({ ordenCompraId: id(n), numero: `OC-2026-000${n}`, terceroComercialId: id(1), terceroRazonSocial: LARGO, centroCostoId: id(7), centroCostoNombre: 'Comercial, publicidad y relaciones institucionales', estado: n === 1 ? 'APROBADA' : 'BORRADOR', monto: GRANDE, creadaEn: '2026-12-20T14:00:00Z', porFacturar: GRANDE, creadaPorLaSesion: false })) },
  { ...COMPRAS, nombre: 'facturas', pestana: 'Facturas de proveedor', url: '**/erp/facturas-de-proveedor?**', visible: 'FAC-2026-0001', items: [factura(1, {}), factura(2, { estado: 'REGISTRADA', cargadaPorLaSesion: true }), factura(3, { estado: 'PAGADA_PARCIAL', montoPagado: bob('234567.89'), saldoPendiente: bob('1000000.00') }), factura(4, { estado: 'ANULADA', anulacionSinAsentar: true })] },
  { ...COMPRAS, nombre: 'anulaciones', pestana: 'Anulaciones', url: '**/erp/anulaciones-pendientes?**', extra: { hayMas: false }, visible: 'El banco rechazó la transferencia', items: [{ anulacionId: id(1), documentoTipo: 'PAGO', documentoId: id(2), numero: 'FAC-2026-0003', terceroRazonSocial: LARGO, monto: GRANDE, motivo: 'El banco rechazó la transferencia', caso: 'NUNCA_SALIO', solicitadaEn: '2026-12-20T14:00:00Z', pedidaPorLaSesion: false }, { anulacionId: id(3), documentoTipo: 'FACTURA', documentoId: id(4), numero: 'FAC-2026-0002', terceroRazonSocial: LARGO, monto: GRANDE, motivo: 'Cargada dos veces', caso: null, solicitadaEn: '2026-12-21T14:00:00Z', pedidaPorLaSesion: true }] },
  { ...COMPRAS, nombre: 'por-reconfirmar', pestana: 'Por reconfirmar', url: '**/erp/documentos-sin-autor?**', extra: { hayMas: false }, visible: 'OC-2026-0009', items: [{ documentoTipo: 'ORDEN', documentoId: id(1), referencia: 'OC-2026-0009', terceroRazonSocial: LARGO }] },
  { nombre: 'cobros', permisos: ['CONTABILIDAD_ERP_COBRAR'], ruta: '/contabilidad/cobros', url: '**/erp/cuentas-por-cobrar?**', visible: 'No consta quién abrió esta cuenta', items: [cuenta(1, {}), cuenta(2, { sinAutor: true }), cuenta(3, { estado: 'COBRADA_PARCIAL', cobrado: bob('234567.89'), saldoPendiente: bob('1000000.00'), sinAsentar: 3 })] },
  { nombre: 'presupuesto', permisos: ['CONTABILIDAD_ERP_PRESUPUESTO'], ruta: '/contabilidad/presupuesto', url: '**/erp/partidas-presupuestarias?**', visible: 'Sobre lo presupuestado', items: [{ partidaId: id(1), presupuestoId: id(9), presupuestoNombre: 'Gastos del ejercicio 2026', estado: 'APROBADO', centroCostoId: id(1), centroCostoNombre: LARGO, cuentaContableId: id(8), periodoContableId: id(7), anio: 2026, mes: 10, fechaInicioPeriodo: '2026-10-01', montoPresupuestado: GRANDE, montoEjecutado: bob('1234567.90') }] },
  { nombre: 'activos', permisos: ['CONTABILIDAD_ERP_ACTIVOS_FIJOS'], ruta: `/contabilidad/activos/${id(3)}`, url: '**/erp/activos?**', visible: 'AF-2026-0001', items: [activo(1, 'ACTIVO'), activo(2, 'DADO_DE_BAJA')] },
  { nombre: 'estados', permisos: ['CONTABILIDAD_ERP_REPORTES'], ruta: '/contabilidad/estados', url: '**/erp/estados-financieros?**', visible: 'Provisorio', items: [1, 2].map((n) => ({ estadoFinancieroId: id(n), tipo: n === 1 ? 'BALANCE_GENERAL' : 'ESTADO_RESULTADOS', anio: 2026, mes: 11, generadoEn: '2026-12-02T14:00:00Z', hashContenido: `${n}a1b2c3d`.repeat(8), provisorio: n === 1 })) },
  { nombre: 'periodos', permisos: ['CONTABILIDAD_ERP_CERRAR', 'CONTABILIDAD_ERP_REPORTES'], ruta: `/contabilidad/periodo/${id(90)}`, url: `**/erp/ejercicios/${id(90)}/periodos`, visible: 'Se está cerrando este período', items: [mes(1, 'CERRADO', { cerradoEn: '2026-02-02T14:00:00Z', totalDebe: '1234567.89', totalHaber: '1234567.89' }), mes(2, 'EN_CIERRE'), mes(3, 'ABIERTO', { facturasSinAprobar: 2 })] },
]

/** Textos recortados por su propia caja: el contenido es más ancho que lo que se ve y no hay cómo desplazarlo. */
const cortados = (page: Page) => page.evaluate(() => [...document.querySelectorAll<HTMLElement>('main *')].filter((e) => {
  const s = getComputedStyle(e)
  const r = e.getBoundingClientRect()
  if (!e.textContent?.trim() || r.width <= 1 || r.height <= 1 || s.visibility === 'hidden' || s.clip !== 'auto' || s.clipPath !== 'none') return false // lo que es solo para el lector de pantalla
  return (s.overflowX === 'hidden' || s.overflowX === 'clip') && e.scrollWidth > e.clientWidth + 1
}).map((e) => `${e.tagName}.${e.className}: ${e.textContent!.trim().slice(0, 40)}`))

for (const tema of ['light', 'dark'] as const) {
  for (const p of PANTALLAS) {
    test(`ERP a 360 · ${p.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: 360, height: 800 })
      await page.emulateMedia({ colorScheme: tema })
      let como: 'datos' | 'vacio' | 'cargando' | 'error' = 'datos'
      for (const otra of PANTALLAS) await page.route(otra.url, (r) => r.fulfill({ json: { items: [], hayMas: false } }))
      await page.route('**/erp/periodos/vigente', (r) => r.fulfill({ json: VIGENTE }))
      await page.route('**/erp/ejercicios?**', (r) => r.fulfill({ json: { items: [{ ejercicioId: id(90), anio: 2026, estado: 'ABIERTO', fechaInicio: '2026-01-01', fechaFin: '2026-12-31', periodos: [] }], proximoAntesDeAnio: null } }))
      await page.route(p.url, (r) => {
        if (como === 'cargando') return
        if (como === 'error') return r.fulfill({ status: 503, json: { codigo: 'AP-SYS-01', mensaje: 'interno', trazaId: 'tz-1' } })
        const items = como === 'vacio' ? [] : p.items
        return r.fulfill({ json: p.nombre === 'periodos' ? { ejercicioId: id(90), anio: 2026, estado: 'ABIERTO', periodos: items } : { items, ...p.extra } })
      })
      await iniciarSesionDePrueba(page, p.permisos)
      const panel = page.locator('main')
      const delErp = page.locator(['compras', 'cobros', 'presupuesto', 'activos', 'estados-generados', 'periodo'].map((n) => `ap-pantalla-de-${n}`).join(', '))
      const abrir = async (que: typeof como) => {
        como = que
        // Salir del todo antes de volver a entrar: si no, la vuelta puede perderse en medio de la ida.
        await navegarSinRecargar(page, '/ayuda')
        await expect(page).toHaveURL(/\/ayuda$/)
        await expect(delErp).toHaveCount(0)
        await navegarSinRecargar(page, p.ruta)
        await expect(delErp).toHaveCount(1)
        if (p.pestana) await page.getByRole('tab', { name: p.pestana }).click()
      }
      const mirar = async () => {
        await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda').toBeLessThanOrEqual(0)
        expect(await cortados(page), 'ningún texto queda cortado').toEqual([])
        await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/360/${p.nombre}-${como}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      await abrir('datos')
      await expect(panel.getByText(p.visible).filter({ visible: true }).first()).toBeVisible()
      await mirar()
      await abrir('vacio')
      await expect(panel.getByText(/no hay|no tiene|todavía no|ningun|sin /i).filter({ visible: true }).first()).toBeVisible()
      await mirar()
      await abrir('cargando')
      await expect(panel.getByRole('status', { name: /^Cargando/ }).first()).toBeVisible()
      await mirar()
      expect(errores, 'consola sin errores').toEqual([])
      await abrir('error')
      await expect(panel.getByRole('button', { name: 'Volver a intentar' }).first()).toBeVisible()
      await expect(page.getByText('interno', { exact: true })).toHaveCount(0)
      await mirar()
    })
  }
}

/** Generar no lista nada: sus estados son antes, mientras se genera, generado y rechazado. */
for (const tema of ['light', 'dark'] as const) {
  test(`ERP a 360 · generar un estado × ${tema}`, async ({ page }) => {
    await page.setViewportSize({ width: 360, height: 800 })
    await page.emulateMedia({ colorScheme: tema })
    let falla = true
    await page.route('**/erp/periodos/vigente', (r) => r.fulfill({ json: VIGENTE }))
    await page.route('**/erp/periodos/*/estados-financieros', async (r) => {
      await soltar
      return falla ? r.fulfill({ status: 503, json: { codigo: 'AP-SYS-01', mensaje: 'interno', trazaId: 'tz-1' } }) : r.fulfill({ status: 201, json: { estadoFinancieroId: id(1), tipo: 'BALANCE_GENERAL', generadoEn: '2026-12-02T14:00:00Z', hashContenido: '1a1b2c3d'.repeat(8), provisorio: true, cuadra: true } })
    })
    let abrirPaso = () => {}
    let soltar = new Promise<void>((r) => { abrirPaso = r })
    const mirar = async (nombre: string) => {
      await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
      expect(await cortados(page), 'ningún texto queda cortado').toEqual([])
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/360/generar-${nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
    }
    await iniciarSesionDePrueba(page, permisosDeCargo('CONTABILIDAD'))
    await navegarSinRecargar(page, `/contabilidad/estados/${id(3)}`)
    const generar = page.getByRole('button', { name: 'Generar el estado financiero' })
    await expect(page.getByText('marzo 2026')).toBeVisible()
    await mirar('antes')
    await generar.click()
    await mirar('generando')
    abrirPaso()
    await expect(page.getByText('tz-1')).toBeVisible()
    await mirar('error')
    falla = false
    soltar = Promise.resolve()
    await generar.click()
    await expect(page.locator('ap-seccion-de-expediente').getByText('Provisorio', { exact: true })).toBeVisible()
    await mirar('generado')
  })
}
