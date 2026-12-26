import { expect, test, type Page } from '@playwright/test'
import { permisosDeCargo } from './apoyo/cargos'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-173 y CU-174 · prueba visual de los pagos sin aplicar (cuotas y recargas) y sus dos diálogos, en 3 viewports × 2 temas. **Backend simulado,
 * declarado**: respuestas SINTÉTICAS con la forma de `PagosSinAplicar` (aportes.yaml) y `RecargasSinAcreditar` (nucleo-financiero.yaml). Prueba diseño, estados y consola; el
 * comportamiento lo prueban `CU173PagoSinAplicarTest` y `CU173ResolucionEntreDosPersonasTest`.
 * Capturas en `.playwright/backoffice/visual/pagos-sin-aplicar/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const OTRA = 'aaaaaaaa-0000-4000-8000-0000000000a1'
const pago = (n: number, mas: object) => ({
  id: `eeeeeeee-0000-4000-8000-00000000000${n}`,
  monto: { monto: '500.00', moneda: 'BOB' },
  referencia: `QR-DEMO-000${n}`,
  motivo: 'CUOTA_CERRADA',
  estado: 'PENDIENTE',
  recibidoEn: '2026-12-25T12:00:00Z',
  sePuedeAplicar: true,
  ...mas,
})
const PAGINA = {
  items: [
    pago(1, {}),
    pago(2, {
      motivo: 'IMPORTE_DISTINTO',
      monto: { monto: '350.50', moneda: 'BOB' },
      propuesta: { id: 'eeeeeeee-0000-4000-8000-0000000000f2', accion: 'APLICAR_A_LA_CUOTA', motivo: 'La persona confirmó que era un pago parcial', propuestaPor: OTRA, propuestaEn: '2026-12-25T13:00:00Z' },
    }),
    pago(3, { motivo: 'IMPORTE_ILEGIBLE', monto: undefined, sePuedeAplicar: false }),
  ],
}
const recarga = (n: number, mas: object) => ({
  id: `ffffffff-0000-4000-8000-00000000000${n}`,
  ordenId: `ffffffff-0000-4000-8000-0000000000a${n}`,
  monto: { monto: '200.00', moneda: 'BOB' },
  referencia: `COBRO-DEMO-000${n}`,
  motivo: 'LIMITE_SUPERADO',
  estado: 'PENDIENTE',
  pagadaEn: '2026-12-24T12:00:00Z',
  recibidaEn: '2026-12-25T12:00:00Z',
  ...mas,
})
const RECARGAS = {
  items: [
    recarga(1, {}),
    recarga(2, {
      motivo: 'IMPORTE_DISTINTO',
      monto: { monto: '180.50', moneda: 'BOB' },
      propuesta: { id: 'ffffffff-0000-4000-8000-0000000000f2', accion: 'ACREDITAR', motivo: 'Pagó menos y pidió que se le sume igual', propuestaPor: OTRA, propuestaEn: '2026-12-25T13:00:00Z' },
    }),
    recarga(3, { motivo: 'SEGUNDO_PAGO' }),
  ],
}
const recargo = (n: number, mas: object) => ({
  pagoId: `dddddddd-0000-4000-8000-00000000000${n}`,
  recargoId: `dddddddd-0000-4000-8000-0000000000a${n}`,
  grupoId: 'dddddddd-0000-4000-8000-0000000000b0',
  monto: { monto: '10.00', moneda: 'BOB' },
  pagadoEn: '2026-12-24T12:00:00Z',
  sePuedePedir: true,
  ...mas,
})
const RECARGOS = {
  items: [
    recargo(1, {}),
    recargo(2, { monto: { monto: '37.50', moneda: 'BOB' }, pedida: { reembolsoId: 'dddddddd-0000-4000-8000-0000000000f2', pedidaPor: OTRA, pedidaEn: '2026-12-25T13:00:00Z' } }),
    recargo(3, { sePuedePedir: false }),
  ],
}
const VISTAS = [
  { nombre: 'datos', status: 200, cuerpo: PAGINA, espera: /Bs\s*350/ },
  { nombre: 'vacio', status: 200, cuerpo: { items: [] }, espera: /No hay cuotas pagadas sin aplicar/ },
  { nombre: 'error', status: 500, cuerpo: { codigo: 'AP-GW-500', mensaje: 'crudo', trazaId: 'traza-visual' }, espera: /no se pudo cargar la información/ },
  { nombre: 'proponer', status: 200, cuerpo: PAGINA, espera: /Bs\s*350/, abrir: 'Proponer' },
  { nombre: 'aprobar', status: 200, cuerpo: PAGINA, espera: /Bs\s*350/, abrir: 'Aprobar' },
  { nombre: 'recargas', status: 200, cuerpo: PAGINA, espera: /Bs\s*180/, recargas: RECARGAS },
  { nombre: 'recargas-vacio', status: 200, cuerpo: PAGINA, espera: /No hay recargas pagadas sin acreditar/, recargas: { items: [] } },
  { nombre: 'recargas-proponer', status: 200, cuerpo: PAGINA, espera: /Bs\s*180/, recargas: RECARGAS, abrir: 'Proponer' },
  { nombre: 'recargos', status: 200, cuerpo: PAGINA, espera: /Bs\s*37/, recargos: RECARGOS },
  { nombre: 'recargos-vacio', status: 200, cuerpo: PAGINA, espera: /No hay recargos por devolver/, recargos: { items: [] } },
] as const

async function preparar(page: Page, vista: (typeof VISTAS)[number]): Promise<void> {
  await page.route(/\/pagos\/sin-aplicar(\?|$)/, (ruta) => ruta.fulfill({ status: vista.status, contentType: 'application/json', body: JSON.stringify(vista.cuerpo) }))
  if ('recargas' in vista) await page.route(/\/billetera\/recargas-sin-acreditar(\?|$)/, (ruta) => ruta.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(vista.recargas) }))
  if ('recargos' in vista) await page.route(/\/pagos\/recargos-por-devolver(\?|$)/, (ruta) => ruta.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(vista.recargos) }))
}

for (const vista of VISTAS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`pagos sin aplicar ${vista.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/40[34]|500/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
        await preparar(page, vista)
        await iniciarSesionDePrueba(page, permisosDeCargo('TESORERIA'))
        await navegarSinRecargar(page, '/operacion/pagos-sin-aplicar')
        await expect(page.getByRole('heading', { level: 1, name: /Pagos sin aplicar/ })).toBeVisible()
        if ('recargas' in vista) await page.getByRole('tab', { name: 'Recargas' }).click()
        if ('recargos' in vista) await page.getByRole('tab', { name: 'Recargos por devolver' }).click()
        await expect(page.getByText(vista.espera).first()).toBeVisible()
        if ('abrir' in vista) {
          await page.getByRole('button', { name: vista.abrir, exact: true }).first().click()
          await expect(page.getByRole('dialog')).toBeVisible()
        }
        await page.screenshot({ path: `../../.playwright/backoffice/visual/pagos-sin-aplicar/${vista.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
