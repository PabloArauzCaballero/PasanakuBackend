import { describe, expect, it } from 'vitest'
import { errorDelAutenticador } from './errores-de-autenticador'

/** L2 · each contract code becomes an actionable message, bound to the field of the call that failed. */
describe('errorDelAutenticador', () => {
  it('correcto: AP-CU04-04 va al campo del código que falló (nuevo o actual)', () => {
    const nuevo = errorDelAutenticador({ mensaje: 'x', codigo: 'AP-CU04-04', estado: 422 }, 'codigo')
    const actual = errorDelAutenticador({ mensaje: 'x', codigo: 'AP-CU04-04', estado: 422 }, 'codigoActual')
    expect(nuevo.campo).toBe('codigo')
    expect(actual.campo).toBe('codigoActual')
    expect(actual.mensaje).toContain('autenticador actual')
  })

  it('correcto: AP-CU04-08 pide un QR nuevo y AP-CU04-09 dice que ya está activo', () => {
    expect(errorDelAutenticador({ mensaje: 'x', codigo: 'AP-CU04-08', estado: 422 }).factorPerdido).toBe(true)
    expect(errorDelAutenticador({ mensaje: 'x', codigo: 'AP-CU04-09', estado: 422 }).yaConfirmado).toBe(true)
  })

  it('límite: AP-CU04-11 explica el plazo de espera sin campo', () => {
    const e = errorDelAutenticador({ mensaje: 'texto del backend', codigo: 'AP-CU04-11', estado: 422 })
    expect(e.campo).toBeUndefined()
    expect(e.mensaje).toContain('plazo de espera')
  })

  it('inválido: sin conexión o 5xx es «no sabemos» y nunca muestra el texto del backend', () => {
    const e = errorDelAutenticador({ mensaje: 'NullPointerException en la base', estado: 503, trazaId: 't-1' })
    expect(e.sinConfirmar).toBe(true)
    expect(e.trazaId).toBe('t-1')
    expect(e.mensaje).not.toContain('NullPointer')
  })
})
