import { describe, expect, it } from 'vitest'
import { errorDelPeriodo, nombreDelExtracto } from './cu15-descargar-extracto'

const HOY = '2026-12-25'

describe('CU-15 · el período del extracto', () => {
  it('correcto: un mes, un solo día y hoy inclusive', () => {
    expect(errorDelPeriodo('2026-12-01', '2026-12-25', HOY)).toEqual({})
    expect(errorDelPeriodo(HOY, HOY, HOY)).toEqual({})
  })

  it('límite: 366 días contando los dos extremos entran; uno más no', () => {
    expect(errorDelPeriodo('2025-12-25', '2026-12-25', HOY)).toEqual({})
    expect(errorDelPeriodo('2025-12-24', '2026-12-25', HOY).desde).toContain('un año')
  })

  it('inválido: vacío, a futuro o al revés, cada uno en su campo', () => {
    expect(errorDelPeriodo('', HOY, HOY)).toHaveProperty('desde')
    expect(errorDelPeriodo('2026-12-01', '', HOY)).toHaveProperty('hasta')
    expect(errorDelPeriodo('2026-12-01', '2026-12-26', HOY)).toHaveProperty('hasta')
    expect(errorDelPeriodo('2026-12-20', '2026-12-19', HOY)).toHaveProperty('desde')
  })

  it('el nombre del archivo no dice de quién es', () => {
    expect(nombreDelExtracto({ desde: '2026-12-01', hasta: '2026-12-25', formato: 'CSV' })).toBe('extracto-aportaya-2026-12-01-a-2026-12-25.csv')
  })
})
