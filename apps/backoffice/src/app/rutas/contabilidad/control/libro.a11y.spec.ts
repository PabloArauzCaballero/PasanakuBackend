import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { abrir, asiento, id, LECTOR, movimiento } from '../listado/libro.apoyo'
import { reembolso, reverso } from '../devoluciones/devoluciones.apoyo'
import { acto, conLista, restitucion } from '../restituciones/restituciones.apoyo'

/** Las pantallas del libro, con datos y con los casos que agregan enlaces y avisos. */
const CASOS: [string, object][] = [
  ['/contabilidad/asientos', { items: [asiento(1), asiento(2, { cuadra: false, moneda: null, totales: [], lineas: [] })] }],
  [`/contabilidad/asientos/${id(1)}`, asiento(1, { situacion: 'REVERSADO', reversadoPor: id(2) })],
  [`/contabilidad/operaciones/RETIRO/${id(1)}`, { clase: 'RETIRO', operacionId: id(1), situacion: 'SIN_ASIENTO', movimientos: [movimiento(1)], reverso: { transaccionOriginalId: id(1) } }],
  [`/contabilidad/operaciones/APORTE/${id(1)}`, { clase: 'APORTE', operacionId: id(1), situacion: 'ASENTADA', movimientos: [movimiento(1)], reverso: { transaccionOriginalId: id(1), impedimento: 'CUOTA_CON_QR' } }],
  ['/contabilidad/devoluciones', { items: [] }],
]

describe('Libro de asientos · accesibilidad', () => {
  it.each(CASOS)('sin violaciones en %s', async (url, cuerpo) => {
    const { http, el, asentar } = await abrir(url, [...LECTOR, 'CONTABILIDAD_ERP_REPORTES', 'REVERSO_SOLICITAR'])
    http.match(() => true).forEach((p) => p.flush(cuerpo))
    await asentar()
    expect(await axe(el())).toHaveNoViolations()
  })

  it('sin violaciones en Devoluciones con filas de las dos clases y sus avisos', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/devoluciones')
    http.expectOne((r) => r.url.endsWith('/billetera/reversos')).flush({ items: [reverso(1, { restitucionPendiente: true }), reverso(2, { estado: 'RECHAZADA', motivoRechazo: 'Estaba bien cobrado.' })] })
    http.expectOne((r) => r.url.endsWith('/pagos/reembolsos')).flush({ items: [reembolso(3)] })
    await asentar()
    expect(el().querySelectorAll('tbody tr')).toHaveLength(3)
    expect(await axe(el())).toHaveNoViolations()
  })

  it('sin violaciones en Restituciones, con un paso esperando, un acuerdo y el formulario abierto', async () => {
    const acuerdo = acto(6, { tipo: 'ACUERDO', recibidoEn: null, asientoId: null, toleranciaDias: 5, cuotas: [{ venceEn: '2026-12-30', monto: '100.00' }] })
    const p = await conLista([restitucion(1, { actos: [acto(5, { estado: 'SOLICITADO' })] }), restitucion(2, { acuerdoAlDia: true, actos: [acuerdo] })])
    expect(await axe(p.el())).toHaveNoViolations()
    ;[...p.el().querySelectorAll('button')].find((b) => b.textContent?.trim() === 'Registrar un paso')!.click()
    await p.asentar()
    expect(await axe(p.el())).toHaveNoViolations()
  })

  it('sin violaciones en el control', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/control')
    http.match(() => true).forEach((p) =>
      p.flush(p.request.url.endsWith('/control')
        ? { desde: '2026-12-01', hasta: '2026-12-10', movimientosRevisados: 1, asientosRevisados: 1, asientosQueNoCuadran: 1, porRevisar: [{ tipo: 'RETIRO', situacion: 'SIN_ASIENTO', cantidad: 1, importe: { monto: '35.00', moneda: 'BOB' } }] }
        : { items: p.request.url.includes('movimientos') ? [movimiento(1)] : [] }),
    )
    await asentar()
    expect(await axe(el())).toHaveNoViolations()
  })
})
