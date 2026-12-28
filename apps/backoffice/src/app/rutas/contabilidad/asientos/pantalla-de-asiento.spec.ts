import { describe, expect, it } from 'vitest'
import { abrir, asiento, enlaces, id, LIBRO } from '../listado/libro.apoyo'

describe('Detalle de un asiento · [UI contra HTTP simulado] CU-192', () => {
  it('muestra debe, haber y totales del servidor, y enlaza con la operación', async () => {
    const { http, el, asentar } = await abrir(`/contabilidad/asientos/${id(7)}`)
    http.expectOne(`${LIBRO}/asientos/${id(7)}`).flush(asiento(7))
    await asentar()
    const texto = el().textContent!
    expect(texto).toContain('Asiento 7')
    expect(texto).toContain('1.1.01')
    expect(texto).toContain('Cuadra: el debe y el haber suman lo mismo.')
    expect(el().querySelectorAll('tfoot tr')).toHaveLength(1)
    expect(enlaces(el())).toContain(`/contabilidad/operaciones/RECARGA/${id(507)}`)
    expect([...el().querySelectorAll('button')].filter((b) => /editar|eliminar|borrar|corregir/i.test(b.textContent ?? ''))).toEqual([])
  })

  it('una transferencia dice de qué billetera es cada línea; sin dato, no inventa', async () => {
    const { http, el, asentar } = await abrir(`/contabilidad/asientos/${id(7)}`)
    const linea = (debe: string, haber: string, billeteraId?: string) => ({ cuentaCodigo: '2.1.01', cuentaNombre: 'Saldos de usuarios', debe, haber, moneda: 'BOB', billeteraId })
    http.expectOne(`${LIBRO}/asientos/${id(7)}`).flush(asiento(7, { lineas: [linea('5.00', '0.00', id(41)), linea('0.00', '5.00', id(42)), linea('0.00', '0.00')] }))
    await asentar()
    const filas = [...el().querySelectorAll('tbody tr th')].map((c) => c.textContent)
    expect(filas[0]).toContain(`Billetera ${id(41)}`)
    expect(filas[1]).toContain(`Billetera ${id(42)}`)
    expect(filas[2]).not.toContain('Billetera')
  })

  it('la reversa se recorre en los dos sentidos sin volver a montar', async () => {
    const { http, h, el, asentar } = await abrir(`/contabilidad/asientos/${id(7)}`)
    http.expectOne(`${LIBRO}/asientos/${id(7)}`).flush(asiento(7, { situacion: 'REVERSADO', reversadoPor: id(8) }))
    await asentar()
    expect(el().textContent).toContain('ya fue corregido')
    expect(enlaces(el())).toContain(`/contabilidad/asientos/${id(8)}`)
    await h.navigateByUrl(`/contabilidad/asientos/${id(8)}`)
    http.expectOne(`${LIBRO}/asientos/${id(8)}`).flush(asiento(8, { situacion: 'REVERSA', reversaDe: id(7), estado: 'REVERSADO' }))
    await asentar()
    expect(el().textContent).toContain('Reversa de otro asiento')
    expect(enlaces(el())).toContain(`/contabilidad/asientos/${id(7)}`)
  })

  it('con dos monedas da un total por cada una y avisa que no cuadra; sin operación, lo dice', async () => {
    const { http, el, asentar } = await abrir(`/contabilidad/asientos/${id(5)}`)
    http.expectOne(`${LIBRO}/asientos/${id(5)}`).flush(
      asiento(5, { cuadra: false, moneda: null, operacion: null, origenTipo: 'AJUSTE', totales: [{ moneda: 'BOB', debe: '5.00', haber: '0.00' }, { moneda: 'USD', debe: '0.00', haber: '5.00' }] }),
    )
    await asentar()
    expect(el().querySelectorAll('tfoot tr')).toHaveLength(2)
    expect(el().textContent).toContain('Este asiento no cuadra')
    expect(el().textContent).toContain('no nació de una operación')
  })

  it.each([
    [404, 'No encontramos ese asiento.'],
    [400, 'No encontramos ese asiento.'],
    [403, 'No tenés acceso a esto.'],
    [500, 'No se pudo cargar el asiento.'],
  ])('%i ⇒ %s', async (status, mensaje) => {
    const { http, el, asentar } = await abrir(`/contabilidad/asientos/${id(1)}`)
    http.expectOne(`${LIBRO}/asientos/${id(1)}`).flush({ mensaje: 'crudo' }, { status, statusText: 'x' })
    await asentar()
    expect(el().textContent).toContain(mensaje)
    expect(el().textContent).not.toContain('crudo')
  })
})
