import { describe, expect, it } from 'vitest'
import { abrir, enlaces, id, LECTOR, LIBRO, movimiento } from '../listado/libro.apoyo'

describe('Operación en el libro · [UI contra HTTP simulado] CU-192', () => {
  const url = (clase: string) => `/contabilidad/operaciones/${clase}/${id(1)}`
  const op = (clase: string, situacion: string, resto: object = {}) => ({ clase, operacionId: id(1), situacion, asiento: null, movimientos: [], ...resto })

  it('con asiento, lleva a él; a la recarga solo si la sesión la puede abrir', async () => {
    const ajeno = await abrir(url('RECARGA'))
    ajeno.http.expectOne(`${LIBRO}/operaciones/RECARGA/${id(1)}`).flush(op('RECARGA', 'ASENTADA', { asiento: { asientoId: id(9), numero: 9 }, movimientos: [movimiento(1, { tipo: 'RECARGA', situacion: 'ASENTADA', asiento: { asientoId: id(9), numero: 9 } })] }))
    await ajeno.asentar()
    expect(ajeno.el().textContent).toContain('Ver el asiento 9')
    expect(enlaces(ajeno.el())).toContain(`/contabilidad/asientos/${id(9)}`)
    expect(enlaces(ajeno.el())).not.toContain(`/operacion/recargas/${id(1)}`)
  })

  it('quien ve recargas tiene el enlace a la recarga', async () => {
    const { http, el, asentar } = await abrir(url('RECARGA'), [...LECTOR, 'ver:operacion', 'RECARGA_VER'])
    http.expectOne(() => true).flush(op('RECARGA', 'SIN_ASIENTO', { movimientos: [movimiento(1)] }))
    await asentar()
    expect(enlaces(el())).toContain(`/operacion/recargas/${id(1)}`)
    expect(el().textContent).toContain('debería tener asiento, pero no lo tiene')
  })

  it.each([
    ['RESCATE', 'SIN_REGLA_CONTABLE', 'todavía no genera asiento'],
    ['TRANSFERENCIA', 'SIN_REGLA_CONTABLE', 'o esta es anterior a que lo generara'],
    ['RETIRO', 'SIN_MOVIMIENTO', 'no tiene ningún movimiento de esta operación'],
    ['ENTREGA', 'SIN_MOVIMIENTO', 'Si ya figura acreditado, falta'],
  ])('%s %s ⇒ explica por qué no hay asiento y no ofrece ninguno', async (clase, situacion, mensaje) => {
    const { http, el, asentar } = await abrir(url(clase))
    http.expectOne(() => true).flush(op(clase, situacion))
    await asentar()
    expect(el().textContent).toContain(mensaje)
    expect(el().textContent).not.toMatch(/Ver el asiento \d/)
  })

  it('una clase inventada en la dirección (400) dice que no existe', async () => {
    const { http, el, asentar } = await abrir(url('INVENTADA'))
    http.expectOne(() => true).flush({}, { status: 400, statusText: 'x' })
    await asentar()
    expect(el().textContent).toContain('Ese tipo de operación no existe.')
  })
})
