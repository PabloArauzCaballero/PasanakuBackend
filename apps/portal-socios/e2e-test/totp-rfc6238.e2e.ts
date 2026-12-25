import { expect, test } from '@playwright/test'
import { codigoTotp, decodificarBase32 } from './apoyo/totp'

/**
 * El TOTP del E2E contra los vectores de prueba del RFC 6238 (apéndice B, HMAC-SHA1, semilla ASCII
 * «12345678901234567890», 8 dígitos). No toca red ni backend: demuestra que el código que escribe la prueba es el
 * que calcularía la aplicación de autenticación. La semilla de este archivo es la pública del RFC, no la de TEST.
 */
const SEMILLA_RFC_BASE32 = 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ'
const VECTORES: readonly [number, string][] = [
  [59, '94287082'],
  [1111111109, '07081804'],
  [1111111111, '14050471'],
  [1234567890, '89005924'],
  [2000000000, '69279037'],
  [20000000000, '65353130'],
]

test.describe('TOTP RFC 6238 (vectores publicados)', () => {
  for (const [segundos, esperado] of VECTORES) {
    test(`t=${segundos}s → ${esperado}`, () => {
      expect(codigoTotp(decodificarBase32(SEMILLA_RFC_BASE32), segundos * 1000, { digitos: 8 })).toBe(esperado)
    })
  }

  test('con 6 dígitos es el sufijo del de 8 (truncado dinámico) y respeta el paso de 30 s', () => {
    const clave = decodificarBase32(SEMILLA_RFC_BASE32)
    expect(codigoTotp(clave, 59_000)).toBe('287082')
    expect(codigoTotp(clave, 59_000)).toBe(codigoTotp(clave, 30_000))
    expect(codigoTotp(clave, 59_000)).not.toBe(codigoTotp(clave, 60_000))
  })

  test('una semilla que no es base32 se rechaza sin mostrarla', () => {
    expect(() => decodificarBase32('no-es-base32-1!')).toThrow('La semilla TOTP no es base32 válida.')
  })
})
