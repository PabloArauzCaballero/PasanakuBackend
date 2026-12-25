import { describe, expect, it } from 'vitest'
import { uuidDe, uuidDePalabras } from '../src/muestra'

/**
 * EJEC10 H20 · `uuidDe` alimenta todo campo `format: uuid` del simulado. El XOR de dos enteros
 * en JS da un int32 CON signo: si sale negativo, `toString(16)` mete un «-» en el crudo y el UUID
 * sale roto (integración 25: `entregas/consultarEntrega.fondeadaPor` = "93473614-6c08-4774-8-b0-…").
 * Las semillas de abajo se eligieron porque su `h1 ^ h2` es negativo (calculado aparte).
 */
const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-8[0-9a-f]{3}-[0-9a-f]{12}$/

describe('uuidDe', () => {
  describe('correcto', () => {
    it('una semilla común da un UUID v4 válido y estable', () => {
      expect(uuidDe('grupoId')).toMatch(UUID_V4)
      expect(uuidDe('grupoId')).toBe(uuidDe('grupoId'))
    })
    it('dos semillas distintas dan UUID distintos', () => {
      expect(uuidDe('grupoId')).not.toBe(uuidDe('cupoId'))
    })
  })

  describe('límite: el hash en sus bordes de 32 bits', () => {
    it('h1 = h2 = 0 da un UUID válido rellenado con ceros', () => {
      expect(uuidDePalabras(0, 0)).toBe('00000000-0000-4000-8000-000000000000')
    })
    it('h1 = h2 = 2^32-1 da un UUID válido (el XOR es 0; la suma desborda a 2^32-2)', () => {
      expect(uuidDePalabras(0xffffffff, 0xffffffff)).toBe('ffffffff-ffff-4fff-8000-0000fffffffe')
    })
    it('h1 = 2^32-1 y h2 = 0: el XOR toca 2^32-1 sin signo', () => {
      expect(uuidDePalabras(0xffffffff, 0)).toBe('ffffffff-0000-4000-8fff-ffffffffffff')
    })
  })

  describe('inválido para el código viejo: XOR negativo', () => {
    it('XOR negativo corto («semilla-74»: -0xc0b46) no mete un guion dentro del UUID', () => {
      expect(uuidDe('semilla-74')).toMatch(UUID_V4)
    })
    it('XOR negativo largo («c»: -0x1ead…) usa los 32 bits sin signo, no corre los tramos', () => {
      // h1 = 3859557458, h2 = 123661778 → h1 ^ h2 sin signo = 0xe152c180.
      expect(uuidDePalabras(3859557458, 123661778)).toBe(uuidDe('c'))
      expect(uuidDe('c').slice(19, 23)).toBe('8152')
    })
    it('las palabras que dan XOR = 0x80000000 (mínimo int32) dan un UUID válido', () => {
      expect(uuidDePalabras(0x80000000, 0)).toMatch(UUID_V4)
      expect(uuidDePalabras(0x80000000, 0).slice(19, 23)).toBe('8000')
    })
    it('barrido: 2000 semillas sintéticas (≈1 de cada 2 con XOR negativo) dan UUID v4 válidos', () => {
      for (let i = 0; i < 2000; i++) expect(uuidDe(`semilla-${i}`)).toMatch(UUID_V4)
    })
  })
})
