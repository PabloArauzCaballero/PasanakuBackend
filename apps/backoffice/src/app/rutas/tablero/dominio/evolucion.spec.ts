import { describe, expect, it } from 'vitest'
import { evolucion, periodoAnterior, periodoEnPalabras, seDibuja } from './evolucion'
import type { IndicadorPublicado } from './indicadores'

const indicador = (cambios: Partial<IndicadorPublicado>): IndicadorPublicado =>
  ({ codigo: 'SALDO_CARGADO', nombre: 'Saldo cargado', valor: '300.0000', unidad: 'BOB', definicionVersion: 'v1', ...cambios }) as IndicadorPublicado
const punto = (periodo: string, valor: string, definicionVersion = 'v1') => ({ periodo, valor, definicionVersion })

describe('evolución de un indicador', () => {
  it('correcto: completa los períodos que faltan como huecos, y empieza donde empiezan los datos', () => {
    const e = evolucion(indicador({ serie: [punto('2026-08', '100.5000'), punto('2026-10', '200.0000')], datosDesde: '2026-08' }), '2026-11')

    expect(e.puntos.map((p) => [p.periodo, p.texto])).toEqual([
      ['agosto de 2026', 'Bs 100,50'],
      ['septiembre de 2026', 'Sin datos publicados'],
      ['octubre de 2026', 'Bs 200,00'],
      ['noviembre de 2026', 'Bs 300,00'],
    ])
    expect(e.puntos[1]!.valor).toBeUndefined()
    expect(e.desde).toBe('agosto de 2026')
    expect(e.haceUnAnio).toBeUndefined()
  })

  it('compara con el mismo mes del año pasado, y no si la fórmula cambió', () => {
    expect(evolucion(indicador({ serie: [punto('2025-11', '250.0000')] }), '2026-11').haceUnAnio).toBe('Bs 250,00')
    const otra = evolucion(indicador({ serie: [punto('2025-11', '250.0000', 'v0')] }), '2026-11')
    expect(otra.haceUnAnio).toBeUndefined()
    expect(otra.puntos.at(-1)!.corte).toBe(true)
  })

  it('límite: con un solo valor no se dibuja', () => {
    expect(seDibuja(evolucion(indicador({ serie: [] }), '2026-11'))).toBe(false)
    expect(seDibuja(evolucion(indicador({ serie: [punto('2026-10', '1.0000')] }), '2026-11'))).toBe(true)
  })

  it('límite: el día cruza el mes, el mes cruza el año y ninguno se corre por la zona horaria', () => {
    expect(periodoAnterior('2026-03-01')).toBe('2026-02-28')
    expect(periodoAnterior('2026-01', 12)).toBe('2025-01')
    expect(periodoAnterior('2026', 2)).toBe('2024')
    expect(periodoEnPalabras('2026-01')).toBe('enero de 2026')
    expect(periodoEnPalabras('2026-10-01')).toBe('1 oct 2026')
  })
})
