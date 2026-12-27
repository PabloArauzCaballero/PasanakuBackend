import { describe, expect, it } from 'vitest'
import { abrir, asiento, boton, enlaces, id, LIBRO, movimiento } from '../listado/libro.apoyo'

const DESEMBOLSOS = 'http://gw/api/v1/desembolsos'
const desembolso = (n: number) => ({ ordenId: id(n), entregaId: id(100 + n), proveedorId: id(1), monto: { monto: '500.00', moneda: 'BOB' }, estado: 'ACREDITADA', intentos: 1, creadaEn: '2026-12-10T12:00:00Z' })
const resumen = (sinAsiento: unknown[], rotos = 0) => ({ desde: '2026-12-01', hasta: '2026-12-10', movimientosRevisados: 40, porRevisar: sinAsiento, asientosRevisados: 30, asientosQueNoCuadran: rotos })
const grupo = (tipo: string, situacion: string, cantidad: number, monto: string, moneda = 'BOB') => ({ tipo, situacion, cantidad, importe: { monto, moneda } })

describe('Control de asientos · [UI contra HTTP simulado] CU-192', () => {
  async function pantalla(url: string, r: unknown, movs: unknown[], rotos: unknown[], des: unknown[] = [], cruce: unknown[] = []) {
    const p = await abrir(url)
    const pedidos = {
      control: p.http.expectOne((x) => x.url === `${LIBRO}/control`),
      movs: p.http.expectOne((x) => x.url === `${LIBRO}/control/movimientos-por-revisar`),
      rotos: p.http.expectOne((x) => x.url === `${LIBRO}/control/asientos-que-no-cuadran`),
      des: p.http.expectOne((x) => x.url === DESEMBOLSOS),
    }
    pedidos.control.flush(r as object)
    pedidos.movs.flush({ items: movs })
    pedidos.rotos.flush({ items: rotos })
    pedidos.des.flush({ items: des })
    await p.asentar()
    if (des.length) p.http.expectOne((x) => x.url === `${LIBRO}/operaciones/ENTREGA`).flush({ items: cruce })
    await p.asentar()
    return { ...p, pedidos }
  }

  it('muestra las tres clases de problema y separa «falta» de «todavía no genera»', async () => {
    const { el, pedidos } = await pantalla(
      '/contabilidad/control?desde=2026-12-01&hasta=2026-12-10',
      resumen([grupo('RETIRO', 'SIN_ASIENTO', 2, '70.00'), grupo('RETIRO', 'SIN_ASIENTO', 1, '5.00', 'USD'), grupo('RECARGA', 'ASIENTO_NO_COINCIDE', 6, '6.00'), grupo('INVERSION', 'SIN_REGLA_CONTABLE', 4, '9.00')], 1),
      [movimiento(3)], [asiento(5, { cuadra: false })],
      [desembolso(1), desembolso(2)], [{ operacionId: id(101), situacion: 'ASENTADA', asiento: { asientoId: id(9), numero: 9 } }, { operacionId: id(102), situacion: 'SIN_MOVIMIENTO', asiento: null }],
    )
    expect(pedidos.control.request.params.get('desde')).toBe('2026-12-01')
    expect(pedidos.movs.request.params.has('situacion')).toBe(false)
    expect(pedidos.des.request.params.getAll('estados')).toEqual(['ACREDITADA'])
    const kpis = [...el().querySelectorAll('ap-tarjeta-kpi')].map((k) => k.querySelector('.valor')!.textContent!.trim())
    expect(kpis).toEqual(['3', '6', '4', '1'])
    expect(el().textContent).toContain('Del 1/12/2026 al 10/12/2026')
    expect(el().textContent).toContain('Falta el asiento en 1 de 2 desembolsos revisados.')
    expect(enlaces(el())).toEqual(expect.arrayContaining([`/contabilidad/operaciones/RETIRO/${id(503)}`, `/contabilidad/asientos/${id(5)}`, `/contabilidad/operaciones/ENTREGA/${id(102)}`]))
    expect(enlaces(el())).not.toContain(`/contabilidad/operaciones/ENTREGA/${id(101)}`)
  })

  it('en orden: lo dice, y no confunde un desembolso sin revisar con uno en orden', async () => {
    const { el } = await pantalla('/contabilidad/control', resumen([]), [], [])
    expect(el().textContent).toContain('todos los asientos cuadran')
    expect(el().textContent).toContain('Ningún movimiento de este período')
    expect(el().textContent).toContain('Todavía no hay desembolsos acreditados.')
  })

  it('si entregas no contesta, esa parte lo dice y el resto sigue', async () => {
    const { http, el, asentar } = await abrir('/contabilidad/control')
    http.expectOne((x) => x.url === DESEMBOLSOS).flush({}, { status: 503, statusText: 'x' })
    http.expectOne((x) => x.url === `${LIBRO}/control`).flush(resumen([]))
    await asentar()
    expect(el().textContent).toContain('No se pudieron comparar las entregas.')
    expect(el().textContent).not.toContain('desembolsos revisados tienen su asiento')
    boton(el(), 'Volver a intentar')!.click()
    http.expectOne((x) => x.url === DESEMBOLSOS)
  })
})
