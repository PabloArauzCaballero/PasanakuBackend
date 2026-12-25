import { describe, expect, it } from 'vitest'
import { enlaceAMapa } from './formato-de-mensaje'

/** D10 (DECISIONES): la ubicación compartida «se abre en Google/Apple Maps» (hallazgo 9 de R0). */
describe('enlaceAMapa', () => {
  it('correcto · arma el enlace universal de Google Maps con las coordenadas validadas', () => {
    expect(enlaceAMapa({ latitud: '-17.78333', longitud: '-63.18210' })).toBe('https://www.google.com/maps/search/?api=1&query=-17.78333%2C-63.1821')
  })

  it('límite · polos y antimeridiano son válidos', () => {
    expect(enlaceAMapa({ latitud: '90', longitud: '-180' })).toBe('https://www.google.com/maps/search/?api=1&query=90%2C-180')
  })

  it('inválido · coordenadas fuera de rango o que no son números no generan enlace', () => {
    expect(enlaceAMapa({ latitud: '90.1', longitud: '0' })).toBeNull()
    expect(enlaceAMapa({ latitud: '1', longitud: 'javascript:alert(1)' })).toBeNull()
    expect(enlaceAMapa(undefined)).toBeNull()
  })
})
