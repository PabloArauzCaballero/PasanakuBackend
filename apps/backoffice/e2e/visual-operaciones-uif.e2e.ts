import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-41 y CU-42 · prueba visual de los formularios de operaciones en 3 viewports × 2 temas y sus estados.
 * **Backend simulado, declarado**: `page.route` responde datos SINTÉTICOS con la forma de cumplimiento.yaml 2.2.0. Prueba
 * diseño, estados y consola; no el servicio. Capturas en `.playwright/backoffice/visual/operaciones-uif/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const usd = (monto: string) => ({ monto, moneda: 'USD' })
const id = (n: number) => `41000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const fila = (n: number, cambios: object) => ({
  registroId: id(n), titularEnmascarado: `****${String(4100 + n)}`, transaccionId: id(100 + n), formulario: 'PCC-01', inciso: 'i', concepto: 'CARGA_BILLETERA', baseNormativa: 'sintética', acumulada: true,
  monto: { monto: '7000.00', moneda: 'BOB' }, montoUsd: usd('1005.75'), acumuladoUsd: usd('1005.75'), umbralUsd: usd('1000.00'), periodo: '2026-12', fechaOperacion: '2026-12-01T16:00:00Z', registradaEn: '2026-12-01T16:00:05Z', declaracion: 'PENDIENTE', ...cambios,
})
const PAGINA = { items: [fila(1, {}), fila(2, { formulario: 'ROG-03', inciso: 'c', concepto: 'ELECTRONICA', acumulada: false, monto: usd('2500.00'), acumuladoUsd: usd('2500.00'), declaracion: 'NO_CORRESPONDE' }), fila(3, { concepto: 'RETIRO_BILLETERA', declaracion: 'DECLARADA' })] }
const AL_DIA = { totalFueraDeReporte: 0, fueraDeReporte: [], porVolverAMedir: 0, totalCorregidas: 0, corregidas: [], totalFormulariosMedidosDeNuevo: 0, formulariosMedidosDeNuevo: [], desde: '2026-11-20', hasta: '2026-12-25', vigenciaDesde: '2026-11-25', totalAnteriores: 3, totalSinFormulario: 0, totalSinMedir: 0, sinFormulario: [], sinMedir: [] }
const INCOMPLETO = { ...AL_DIA, totalSinFormulario: 1, totalSinMedir: 1, sinFormulario: [{ transaccionId: id(201), formulario: 'ROG-03', fechaOperacion: '2026-12-02' }], sinMedir: [{ transaccionId: id(202), motivo: 'PENDIENTE_TIPO_CAMBIO', moneda: 'BOB', fechaOperacion: '2026-12-03', recibidaEn: '2026-12-03T12:00:00Z' }] }
const deNuevo = (n: number, ahora: string, alcanza: boolean) => ({ registroId: id(300 + n), formulario: 'PCC-01', periodo: '2026-12', antesUsd: usd('10057.50'), ahoraUsd: usd(ahora), umbralUsd: usd('1000.00'), alcanza, medidoEn: '2026-12-05T12:00:00Z' })
const CORREGIDO = { ...AL_DIA, porVolverAMedir: 2, totalCorregidas: 1, corregidas: [{ transaccionId: id(203), fechaOperacion: '2026-12-04', antesUsd: usd('10057.50'), ahoraUsd: usd('1005.75'), cambioAntes: '0.696000', cambioAhora: '6.960000', medidaAntesEn: '2026-12-04T12:00:00Z', corregidaEn: '2026-12-05T12:00:00Z' }], totalFormulariosMedidosDeNuevo: 2, formulariosMedidosDeNuevo: [deNuevo(1, '905.75', false), deNuevo(2, '1005.75', true)] }
const ERROR = { codigo: 'AP-CU41-05', mensaje: 'x', trazaId: 'traza-visual' }
const ESTADOS = [
  { nombre: 'datos', lista: [200, PAGINA], control: [200, AL_DIA], espera: /Al día\./ },
  { nombre: 'incompleto', lista: [200, PAGINA], control: [200, INCOMPLETO], espera: /Falta 1 formulario/ },
  { nombre: 'corregido', lista: [200, PAGINA], control: [200, CORREGIDO], espera: /Vuelto a medir/ },
  { nombre: 'vacio', lista: [200, { items: [] }], control: [200, AL_DIA], espera: /No hay formularios con estos filtros/ },
  { nombre: 'error', lista: [422, ERROR], control: [422, ERROR], espera: /El filtro de la lista no es válido/ },
  { nombre: 'cargando', lista: null, control: null, espera: /Información reservada/ },
] as const

async function responder(page: Page, ruta: RegExp, respuesta: readonly [number, unknown] | null): Promise<void> {
  await page.route(ruta, async (r) => {
    if (respuesta) await r.fulfill({ status: respuesta[0], contentType: 'application/json', body: JSON.stringify(respuesta[1]) })
  })
}

for (const estado of ESTADOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`operaciones ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/422/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await responder(page, /\/uif\/operaciones\/formularios(\?|$)/, estado.lista)
        await responder(page, /\/uif\/operaciones\/control$/, estado.control)
        await iniciarSesionDePrueba(page, ['OPERACIONES_RELEVANTES_VER'])
        await navegarSinRecargar(page, '/cumplimiento/uif/operaciones')
        await expect(page.getByRole('heading', { level: 1, name: /Formularios de operaciones/ })).toBeVisible()
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        await page.screenshot({ path: `../../.playwright/backoffice/visual/operaciones-uif/${estado.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza a lo ancho').toBeLessThanOrEqual(0)
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
