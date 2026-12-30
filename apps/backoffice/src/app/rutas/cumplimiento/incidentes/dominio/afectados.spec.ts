import { describe, expect, it } from 'vitest'
import { leerIdentificadores, MAXIMO } from './afectados'
import { OTRA, PERSONA } from '../incidente.pruebas'

describe('leerIdentificadores', () => {
  it('correcto: uno por renglón, sin importar espacios, mayúsculas ni renglones vacíos', () => {
    expect(leerIdentificadores(`\n  ${PERSONA.toUpperCase()} \r\n\n${OTRA}\n`)).toEqual({ ids: [PERSONA, OTRA] })
  })
  it.each([
    ['', 'Pegá al menos un identificador.'],
    [`${PERSONA}\nAna Pérez\n4567890`, 'No es un identificador de persona: renglón 2, 3.'],
    [`${PERSONA}\n${OTRA}\n${PERSONA}`, 'Está repetido: renglón 3.'],
  ])('inválido: «%s» se rechaza con su renglón', (texto, error) => {
    expect(leerIdentificadores(texto)).toEqual({ ids: [], error })
  })
  it('el error no repite lo escrito: puede ser el nombre de alguien', () => {
    expect(leerIdentificadores('Ana Pérez').error).not.toContain('Ana')
  })
  it('límite: el máximo pasa y uno más no', () => {
    const id = (i: number) => `ea000000-0000-4000-8000-${String(i).padStart(12, '0')}`
    const muchos = (n: number) => Array.from({ length: n }, (_, i) => id(i)).join('\n')
    expect(leerIdentificadores(muchos(MAXIMO)).ids).toHaveLength(MAXIMO)
    expect(leerIdentificadores(muchos(MAXIMO + 1)).error).toContain('2001')
  })
})
