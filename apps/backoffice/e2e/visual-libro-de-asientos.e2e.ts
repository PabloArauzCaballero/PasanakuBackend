import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-192 y CU-193 · prueba visual del libro, el detalle, la ficha de una operación y el control, en 3 anchos × 2 temas.
 * **Backend simulado, declarado**: `page.route` con datos SINTÉTICOS y la forma de nucleo-financiero.yaml 3.1.0. Prueba diseño,
 * estados y consola; el comportamiento lo prueban `CU192*Test` y `CU193ExportarTest`. Capturas en `.playwright/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const id = (n: number) => `aaaaaaaa-0000-4000-8000-${String(n).padStart(12, '0')}`
const linea = (cuentaCodigo: string, cuentaNombre: string, debe: string, haber: string, moneda = 'BOB') => ({ cuentaCodigo, cuentaNombre, debe, haber, moneda })
const asiento = (n: number, tipo: string, clase: string, glosa: string, resto: object = {}) => ({
  asientoId: id(n), numero: n, fecha: '2026-12-10T15:20:00Z', glosa, origenTipo: 'BILLETERA', origenId: id(900 + n), estado: 'CONFIRMADO', situacion: 'VIGENTE',
  reversaDe: null, reversadoPor: null, cuadra: true, moneda: 'BOB', totalDebe: '1240.50', totalHaber: '1240.50', totales: [{ moneda: 'BOB', debe: '1240.50', haber: '1240.50' }],
  operacion: { clase, operacionId: id(500 + n), transaccionId: id(900 + n), tipoDeMovimiento: tipo },
  lineas: [linea('2.1.01', 'Saldos de usuarios en billetera', '1240.50', '0.00'), linea('1.1.01', 'Bancos · cuenta de custodia', '0.00', '1235.50'), linea('4.1.01', 'Ingresos por comisiones', '0.00', '5.00')],
  ...resto,
})
const ROTO = asiento(1039, 'AJUSTE_OPERATIVO', 'MOVIMIENTO', 'Asiento con dos monedas', { cuadra: false, moneda: null, totalDebe: null, totalHaber: null, totales: [{ moneda: 'BOB', debe: '5.00', haber: '0.00' }, { moneda: 'USD', debe: '0.00', haber: '5.00' }], lineas: [linea('1.1.01', 'Bancos', '5.00', '0.00'), linea('2.1.02', 'Saldos en dólares', '0.00', '5.00', 'USD')] })
const REVERSADO = asiento(1041, 'RETIRO', 'RETIRO', `Retiro a cuenta bancaria, orden ${id(541)}`, {
  situacion: 'REVERSADO', reversadoPor: id(1042),
  lineas: [{ ...linea('2.1.01', 'Saldos de usuarios en billetera', '1240.50', '0.00'), billeteraId: id(41) }, linea('1.1.01', 'Bancos · cuenta de custodia', '0.00', '1235.50'), linea('4.1.01', 'Ingresos por comisiones', '0.00', '5.00')],
})
const LIBRO = { items: [asiento(1042, 'REVERSO', 'MOVIMIENTO', `Reversa: CU-14 ERROR_OPERATIVO, solicitud ${id(77)}`, { situacion: 'REVERSA', reversaDe: id(1041), estado: 'REVERSADO' }), REVERSADO, asiento(1040, 'RECARGA', 'RECARGA', `Recarga de saldo, orden ${id(540)}`), ROTO], proximoAntesDeNumero: 1039 }
const mov = (n: number, tipo: string, clase: string, monto: string, situacion = 'SIN_ASIENTO', moneda = 'BOB') => ({ transaccionId: id(n), secuencia: n, tipo, importe: { monto, moneda }, ocurridoEn: '2026-12-09T14:00:00Z', situacion, clase, operacionId: id(500 + n), asiento: null })
const CONTROL = {
  desde: '2026-11-25', hasta: '2026-12-25', movimientosRevisados: 1284, asientosRevisados: 1190, asientosQueNoCuadran: 1,
  porRevisar: [
    { tipo: 'RETIRO', situacion: 'ASIENTO_NO_COINCIDE', cantidad: 1, importe: { monto: '100.00', moneda: 'BOB' } },
    { tipo: 'COMPRA_A_ALIADO', situacion: 'SIN_ASIENTO', cantidad: 2, importe: { monto: '310.00', moneda: 'BOB' } },
    { tipo: 'RESCATE_INVERSION', situacion: 'SIN_REGLA_CONTABLE', cantidad: 87, importe: { monto: '15420.75', moneda: 'BOB' } },
  ],
}
const desembolso = (n: number) => ({ ordenId: id(n), entregaId: id(100 + n), proveedorId: id(1), monto: { monto: '6000.00', moneda: 'BOB' }, estado: 'ACREDITADA', intentos: 1, creadaEn: '2026-12-08T12:00:00Z' })

type Ruta = [RegExp, unknown, number?]
/** El servidor todavía no contestó: la petición queda abierta. */
const SIN_RESPUESTA = 0
const CARGANDO = 'Cargando los asientos'
const PANTALLAS: { nombre: string; url: string; titulo: RegExp; espera: RegExp | typeof CARGANDO; rutas: Ruta[] }[] = [
  { nombre: 'libro', url: '/contabilidad/asientos', titulo: /Libro de asientos/, espera: /Asiento con dos monedas/, rutas: [[/contabilidad\/asientos/, LIBRO]] },
  { nombre: 'libro-cargando', url: '/contabilidad/asientos', titulo: /Libro de asientos/, espera: CARGANDO, rutas: [[/contabilidad\/asientos/, null, SIN_RESPUESTA]] },
  { nombre: 'libro-vacio', url: '/contabilidad/asientos?moneda=USD', titulo: /Libro de asientos/, espera: /Ningún asiento coincide/, rutas: [[/contabilidad\/asientos/, { items: [] }]] },
  { nombre: 'libro-error', url: '/contabilidad/asientos', titulo: /Libro de asientos/, espera: /No se pudo cargar el libro/, rutas: [[/contabilidad\/asientos/, { codigo: 'X', trazaId: 'traza-visual' }, 500]] },
  { nombre: 'asiento', url: `/contabilidad/asientos/${id(1041)}`, titulo: /Asiento 1041/, espera: /Cuadra: el debe/, rutas: [[/contabilidad\/asientos\//, REVERSADO]] },
  { nombre: 'asiento-roto', url: `/contabilidad/asientos/${id(1039)}`, titulo: /Asiento 1039/, espera: /Este asiento no cuadra/, rutas: [[/contabilidad\/asientos\//, ROTO]] },
  { nombre: 'operacion', url: `/contabilidad/operaciones/RESCATE/${id(1)}`, titulo: /Rescate de inversión/, espera: /Todavía no genera asiento/, rutas: [[/contabilidad\/operaciones\//, { clase: 'RESCATE', operacionId: id(1), situacion: 'SIN_REGLA_CONTABLE', movimientos: [mov(1, 'RESCATE_INVERSION', 'RESCATE', '35.00', 'SIN_REGLA_CONTABLE')] }]] },
  {
    nombre: 'control', url: '/contabilidad/control', titulo: /Control de asientos/, espera: /Falta el asiento en 1 de 2/,
    rutas: [
      [/contabilidad\/control(\?|$)/, CONTROL],
      [/movimientos-por-revisar/, { items: [mov(12, 'COMPRA_A_ALIADO', 'COMPRA', '210.00'), mov(11, 'COMPRA_A_ALIADO', 'COMPRA', '100.00')] }],
      [/asientos-que-no-cuadran/, { items: [ROTO] }],
      [/\/desembolsos/, { items: [desembolso(1), desembolso(2)] }],
      [/operaciones\/ENTREGA/, { items: [{ operacionId: id(101), situacion: 'ASENTADA', asiento: { asientoId: id(9), numero: 9 } }, { operacionId: id(102), situacion: 'SIN_MOVIMIENTO' }] }],
    ],
  },
]

async function sinDesborde(page: Page): Promise<void> {
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
}

for (const p of PANTALLAS) {
  for (const v of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`${p.nombre} — ${v.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
        })
        for (const [patron, cuerpo, status] of p.rutas) await page.route((u) => u.pathname.startsWith('/api/') && patron.test(u.href), (r) => status === SIN_RESPUESTA ? undefined : r.fulfill({ status: status ?? 200, contentType: 'application/json', body: JSON.stringify(cuerpo) }))
        await page.setViewportSize({ width: v.width, height: v.height })
        await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
        await iniciarSesionDePrueba(page, ['CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_REPORTES'])
        await navegarSinRecargar(page, p.url)
        await expect(page.getByRole('heading', { level: 1, name: p.titulo })).toBeVisible()
        if (p.espera === CARGANDO) await expect(page.getByLabel(CARGANDO)).toBeVisible()
        else await expect(page.getByText(p.espera).first()).toBeVisible()
        // En tablet la tabla se desplaza a lo ancho: que un asiento está reversado se tiene que ver antes de desplazarla.
        if (p.nombre === 'libro' && v.nombre !== 'movil') await expect(page.getByRole('row').filter({ hasText: id(541) }).getByText('Reversado', { exact: true })).toBeInViewport({ ratio: 1 })
        if (p.nombre.startsWith('asiento')) for (const importe of await page.getByRole('table').first().locator('ap-monto').all()) await expect(importe, 'ningún importe cortado').toBeInViewport({ ratio: 1 })
        await sinDesborde(page)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/libro/${p.nombre}.${v.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores').toEqual([])
      })
    }
  }
}
