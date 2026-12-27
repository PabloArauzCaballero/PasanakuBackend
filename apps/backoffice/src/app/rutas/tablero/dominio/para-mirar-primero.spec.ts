import { describe, expect, it } from 'vitest'
import type { Tarjeta } from './indicadores'
import { clavesDe, periodoAnterior } from './para-mirar-primero'

const con = (codigo: string, diferencia?: Tarjeta['diferencia'], estado: Tarjeta['estado'] = 'valor'): Tarjeta => ({ codigo, nombre: codigo, grupo: 'g', estado, diferencia })

describe('para mirar primero', () => {
  it('correcto: lo que falta va antes que lo negativo y lo que sobra', () => {
    expect(clavesDe([con('A', 'sobra'), con('B', 'negativo'), con('C', 'falta'), con('D')]).map((k) => k.codigo)).toEqual(['C', 'B', 'A'])
  })

  it('límite: lo que cuadra y lo que está oculto no se anuncian', () => {
    expect(clavesDe([con('A', 'cuadra'), con('B', 'falta', 'suprimido')])).toEqual([])
  })

  it('límite: el período anterior cruza el mes y el año', () => {
    expect([periodoAnterior('2026-01'), periodoAnterior('2026-03-01'), periodoAnterior('2026-01-01'), periodoAnterior('2026')]).toEqual(['2025-12', '2026-02-28', '2025-12-31', '2025'])
  })
})
