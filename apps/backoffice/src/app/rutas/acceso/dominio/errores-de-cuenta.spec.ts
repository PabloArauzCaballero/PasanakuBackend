import { describe, expect, it } from 'vitest'
import { errorDeCuenta, rechazoDeFirmaDeCuenta } from './errores-de-cuenta'

/** Translation of `/cuenta/*` rejections, focused on the step-up of a recovery approval (AP-CU08-09). */
describe('errores-de-cuenta · step-up de la aprobación', () => {
  it('correcto: AP-CU08-09 va al campo del código con un mensaje accionable', () => {
    const e = errorDeCuenta({ codigo: 'AP-CU08-09', estado: 422, mensaje: 'crudo' })
    expect(e.campo).toBe('codigo')
    expect(e.mensaje).toContain('segundo factor')
    expect(e.mensaje).not.toContain('crudo')
  })

  it('límite: un rechazo de la verificación (AP-CU04-04) es del código, no de una invitación', () => {
    const r = rechazoDeFirmaDeCuenta({ codigo: 'AP-CU04-04', estado: 422, mensaje: 'crudo' })
    expect(r.campo).toBe('codigo')
    expect(r.mensaje).not.toContain('invitación')
  })

  it('inválido: lo que no es del segundo factor queda arriba del formulario', () => {
    expect(rechazoDeFirmaDeCuenta({ codigo: 'AP-CU09-09', estado: 403, mensaje: 'crudo' })).toEqual({ mensaje: 'No podés decidir tu propia solicitud. La tiene que decidir otra persona con este mismo permiso.' })
    expect(rechazoDeFirmaDeCuenta({ codigo: 'AP-CU08-09', estado: 422, mensaje: 'crudo' }).campo).toBe('codigo')
  })
})
