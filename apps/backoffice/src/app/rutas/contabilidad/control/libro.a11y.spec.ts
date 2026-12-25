import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { abrir, asiento, id, LECTOR, movimiento } from '../listado/libro.apoyo'

/** Las cuatro pantallas del libro, con datos y con los casos que agregan enlaces y avisos. */
const CASOS: [string, object][] = [
  ['/contabilidad/asientos', { items: [asiento(1), asiento(2, { cuadra: false, moneda: null, totales: [], lineas: [] })] }],
  [`/contabilidad/asientos/${id(1)}`, asiento(1, { situacion: 'REVERSADO', reversadoPor: id(2) })],
  [`/contabilidad/operaciones/RETIRO/${id(1)}`, { clase: 'RETIRO', operacionId: id(1), situacion: 'SIN_ASIENTO', movimientos: [movimiento(1)] }],
]

describe('Libro de asientos · accesibilidad', () => {
  it.each(CASOS)('sin violaciones en %s', async (url, cuerpo) => {
    const { http, el, asentar } = await abrir(url, [...LECTOR, 'CONTABILIDAD_ERP_REPORTES'])
    http.match(() => true).forEach((p) => p.flush(cuerpo))
    await asentar()
    expect(await axe(el())).toHaveNoViolations()
  })

  it('sin violaciones en el control', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/control')
    http.match(() => true).forEach((p) =>
      p.flush(p.request.url.endsWith('/control')
        ? { desde: '2026-12-01', hasta: '2026-12-10', movimientosRevisados: 1, asientosRevisados: 1, asientosQueNoCuadran: 1, sinAsiento: [{ tipo: 'RETIRO', situacion: 'SIN_ASIENTO', cantidad: 1, importe: { monto: '35.00', moneda: 'BOB' } }] }
        : { items: p.request.url.includes('movimientos') ? [movimiento(1)] : [] }),
    )
    await asentar()
    expect(await axe(el())).toHaveNoViolations()
  })
})
