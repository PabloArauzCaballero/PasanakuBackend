import { describe, expect, it } from 'vitest'
import { DireccionesRotas } from './direcciones-rotas'

describe('DireccionesRotas', () => {
  const serializador = new DireccionesRotas()

  it('un fragmento mal formado abre la misma página, sin él', () => {
    expect(serializador.serialize(serializador.parse('/comprobar-extracto#%'))).toBe('/comprobar-extracto')
  })

  it('uno bien formado queda igual', () => {
    expect(serializador.parse('/comprobar-extracto#AP15T-5N9KZ').fragment).toBe('AP15T-5N9KZ')
  })

  it('una ruta rota sigue siendo un error: no se adivina a dónde iba', () => {
    expect(() => serializador.parse('/preguntas/%#x')).toThrow()
  })
})
