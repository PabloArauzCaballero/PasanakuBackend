import { describe, expect, it } from 'vitest'
import { errorDe, errorGeneral, traducirRechazo } from './rechazos'

/** L3.H3 · Los rechazos del servidor van al campo que los causó (regla 95.3.2); lo demás, arriba del formulario. */
describe('traducirRechazo · alta del socio', () => {
  it('aceptado · AP-CU149-05 va al titular con el texto propio, no el del servidor', () => {
    const r = traducirRechazo({ mensaje: 'crudo', codigo: 'AP-CU149-05', estado: 422, trazaId: 't' })
    expect(r.campo).toBe('titularNombre')
    expect(r.mensaje).toContain('razón social')
    expect(errorDe(r, 'titularNombre')).toBe(r.mensaje)
    expect(errorGeneral(r)).toBeNull()
  })

  it('límite · un 413 es del archivo que se subió (o de la planilla, si se indica)', () => {
    expect(traducirRechazo({ mensaje: 'x', estado: 413 }).campo).toBe('archivo')
    expect(traducirRechazo({ mensaje: 'x', estado: 413 }, 'planilla').campo).toBe('planilla')
  })

  it('límite · un 503 sin código propio explica que no se cambió nada', () => {
    const r = traducirRechazo({ mensaje: 'x', estado: 503 })
    expect(r.mensaje).toContain('No se cambió nada')
    expect(r.campo).toBeUndefined()
  })

  it('inválido · algo que no es un error traducido no filtra nada crudo', () => {
    const r = traducirRechazo(new Error('stack del backend'))
    expect(r.mensaje).not.toContain('stack')
    expect(errorGeneral(r)).toBe(r)
  })

  it('inválido · un código desconocido conserva el mensaje del catálogo general y no inventa campo', () => {
    const r = traducirRechazo({ mensaje: 'Algo salió mal.', codigo: 'AP-XX-99', estado: 422 })
    expect(r).toMatchObject({ mensaje: 'Algo salió mal.' })
    expect(r.campo).toBeUndefined()
  })

  it('R1-6 · aceptado · un 422 de validación del motivo va al campo `motivo` si la pantalla lo indica', () => {
    const r = traducirRechazo({ mensaje: 'motivo fuera de rango', estado: 422 }, 'archivo', 'motivo')
    expect(r.campo).toBe('motivo')
    expect(errorDe(r, 'motivo')).toBe('motivo fuera de rango')
    expect(errorGeneral(r)).toBeNull()
  })

  it('R1-6 · límite · un 422 con texto propio y sin campo (ya resuelto) sigue arriba, no en el motivo', () => {
    const r = traducirRechazo({ mensaje: 'x', codigo: 'AP-CU143-07', estado: 422 }, 'archivo', 'motivo')
    expect(r.campo).toBeUndefined()
    expect(errorGeneral(r)).toBe(r)
  })

  it('R1-6 · límite · un 422 con código de campo propio conserva ese campo, no el del motivo', () => {
    expect(traducirRechazo({ mensaje: 'x', codigo: 'AP-CU149-05', estado: 422 }, 'archivo', 'motivo').campo).toBe('titularNombre')
  })

  it('R1-6 · inválido · un 409 o un 503 no se atan al motivo', () => {
    expect(traducirRechazo({ mensaje: 'x', estado: 409 }, 'archivo', 'motivo').campo).toBeUndefined()
    expect(traducirRechazo({ mensaje: 'x', estado: 503 }, 'archivo', 'motivo').campo).toBeUndefined()
  })
})
