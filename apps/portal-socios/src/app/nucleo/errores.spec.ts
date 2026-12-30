import { describe, expect, it } from 'vitest'
import { traducir } from './errores'

describe('Un código que todavía no se puede mandar', () => {
  it('dice desde cuándo pedir otro, en hora de La Paz y sin adelantarse', () => {
    for (const codigo of ['AP-CU04-15', 'AP-CU04-17']) {
      const e = traducir(422, { codigo, detalle: { desde: '2026-12-28T04:05:20.123Z' } })
      expect(e.mensaje).toBe('Por ahora no podemos mandarte otro código. Volvé a pedirlo a partir del 28 dic 2026, 00:06 (La Paz).')
    }
  })

  it('sin ese dato, o si no se entiende, usa el mensaje de siempre', () => {
    for (const detalle of [undefined, {}, { desde: null }, { desde: 'mañana' }, { desde: '2026-12-28' }, { desde: 5 }]) {
      expect(traducir(422, { codigo: 'AP-CU04-15', detalle }).mensaje).toBe('No pudimos enviarte el correo. Esperá un momento y probá de nuevo.')
    }
  })

  it('un código que no habla de esperar no cambia por traer una fecha', () => {
    expect(traducir(422, { codigo: 'AP-CU04-08', detalle: { desde: '2026-12-28T04:05:20Z' } }).mensaje).toContain('Escribí un código nuevo')
  })
})
