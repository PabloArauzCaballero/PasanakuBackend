import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'
import { guardiaDeEvidencia } from '../scripts/guardias.mjs'

/**
 * dec11 lote8 · la app móvil mandó el código de 6 dígitos en `factorMfa` y nadie lo notó porque el simulado
 * respondía 201 a todo. Tres niveles del contrato de `POST /billetera/retiros` (evidenciaMfa = JWT de identidad).
 */
const RETIROS = '/billetera/retiros'
const JWT = 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1In0.firma_de_prueba'
const base = { cuentaBilleteraId: '11111111-1111-4111-8111-111111111111', instrumentoDestinoId: '22222222-2222-4222-8222-222222222222', monto: { monto: '50.00', moneda: 'BOB' } }

describe('guardia de la evidencia del retiro', () => {
  describe('correcto', () => {
    it('un retiro con la evidencia (JWT) pasa', () => {
      expect(guardiaDeEvidencia('POST', RETIROS, { ...base, evidenciaMfa: JWT })).toBeNull()
    })
  })

  describe('límite', () => {
    it('una lectura (GET) o un cuerpo ausente no se tocan', () => {
      expect(guardiaDeEvidencia('GET', RETIROS, undefined)).toBeNull()
      expect(guardiaDeEvidencia('POST', RETIROS, undefined)).toBeNull()
    })
    it('otra ruta sin evidencia no se toca', () => {
      expect(guardiaDeEvidencia('POST', '/billetera/recargas', { monto: '1.00' })).toBeNull()
    })
    it('un JWT con la tercera parte vacía (firma recortada) sigue siendo de tres partes', () => {
      expect(guardiaDeEvidencia('POST', RETIROS, { ...base, evidenciaMfa: 'aaaa.bbbb.' })).toBeNull()
    })
  })

  describe('inválido', () => {
    it('el código crudo en factorMfa (el defecto de la app) se rechaza con AP-CU11-07', () => {
      const r = guardiaDeEvidencia('POST', RETIROS, { ...base, factorMfa: '123456' })
      expect(r?.estado).toBe(422)
      expect(r?.cuerpo.codigo).toBe('AP-CU11-07')
    })
    it('el código crudo en evidenciaMfa se rechaza con AP-CU11-07', () => {
      expect(guardiaDeEvidencia('POST', RETIROS, { ...base, evidenciaMfa: '123456' })?.cuerpo.codigo).toBe('AP-CU11-07')
    })
    it('sin ninguna evidencia se rechaza con AP-CU11-02', () => {
      expect(guardiaDeEvidencia('POST', RETIROS, base)?.cuerpo.codigo).toBe('AP-CU11-02')
    })
    it('una evidencia de socio que es un código también se rechaza', () => {
      expect(guardiaDeEvidencia('POST', '/billeteras/socio/retiros', { monto: { monto: '1.00', moneda: 'BOB' }, evidenciaMfa: '654321' })?.estado).toBe(422)
    })
  })

  it('el servidor simulado usa estas guardias (no quedan sin conectar)', () => {
    const servidor = readFileSync(new URL('../scripts/servidor-mock.mjs', import.meta.url), 'utf8')
    expect(servidor).toContain("from './guardias.mjs'")
    expect(servidor).toContain('fetch: conGuardias')
  })
})
