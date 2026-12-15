import { describe, expect, it } from 'vitest'
import type { ParametroFinanciero, VersionDeParametro } from '../dominio/cu132-parametros'
import { estadoVisible, motivoValido, repartirPropuestas } from './flujo-de-cuatro-ojos'

/** L10 · Estado visible y reparto de la bandeja. Operadores e importes sintéticos. */
const AHORA = new Date('2026-12-12T12:00:00Z')
const version = (estado: string, vigenteDesde: string, propuestoPor = 'op-a') => ({ id: `${estado}-${vigenteDesde}`, codigo: 'P', valor: '1', vigenteDesde, estado, propuestoPor }) as unknown as VersionDeParametro

describe('flujo de cuatro ojos · estado visible', () => {
  it('correcto: PROPUESTA es pendiente y RECHAZADA es rechazada, sin importar la vigencia', () => {
    expect(estadoVisible(version('PROPUESTA', '2020-01-01T00:00:00Z'), AHORA)).toBe('PENDIENTE')
    expect(estadoVisible(version('RECHAZADA', '2030-01-01T00:00:00Z'), AHORA)).toBe('RECHAZADA')
  })

  it('límite: APROBADA con vigencia futura es «aprobada»; desde el instante exacto de su vigencia es «aplicada»', () => {
    expect(estadoVisible(version('APROBADA', '2026-12-12T12:00:01Z'), AHORA)).toBe('APROBADA')
    expect(estadoVisible(version('APROBADA', '2026-12-12T12:00:00Z'), AHORA)).toBe('APLICADA')
    expect(estadoVisible(version('APROBADA', '2026-01-01T00:00:00Z'), AHORA)).toBe('APLICADA')
  })
})

describe('flujo de cuatro ojos · bandeja', () => {
  const parametros = [
    { codigo: 'A', propuestas: [version('PROPUESTA', '2027-01-01T00:00:00Z', 'op-a'), version('PROPUESTA', '2027-02-01T00:00:00Z', 'op-b')] },
    { codigo: 'B', propuestas: [] },
  ] as unknown as ParametroFinanciero[]

  it('correcto: lo de otra persona va a «para mí»; lo mío, aparte', () => {
    const { paraMi, mias } = repartirPropuestas(parametros, 'op-a')
    expect(paraMi.map((p) => p.version.propuestoPor)).toEqual(['op-b'])
    expect(mias.map((p) => p.version.propuestoPor)).toEqual(['op-a'])
  })

  it('inválido: sin sujeto en la sesión no se adivina: nada es mío y el servidor decide', () => {
    const { paraMi, mias } = repartirPropuestas(parametros, null)
    expect(paraMi).toHaveLength(2)
    expect(mias).toHaveLength(0)
  })

  it('vacío: sin propuestas, las dos listas quedan vacías', () => {
    expect(repartirPropuestas([], 'op-a')).toEqual({ paraMi: [], mias: [] })
  })
})

describe('flujo de cuatro ojos · motivo', () => {
  it('límite: 9 útiles no, 10 sí, 500 sí, 501 no; los espacios no cuentan', () => {
    expect(motivoValido('123456789')).toBe(false)
    expect(motivoValido('  123456789  ')).toBe(false)
    expect(motivoValido('1234567890')).toBe(true)
    expect(motivoValido('x'.repeat(500))).toBe(true)
    expect(motivoValido('x'.repeat(501))).toBe(false)
  })
})
