import { describe, expect, it } from 'vitest'
import { tarjetas, type IndicadorPublicado, type SalidaTablero } from './indicadores'

const FALTANTE = { codigo: 'DIFERENCIA_DE_CUSTODIA', nombre: 'Sin explicar', grupo: 'g' }

function conAnterior(codigo: string, version = 'v1', periodo = '2026-10'): string | undefined {
  const indicador = {
    codigo,
    valor: '-400.0000',
    unidad: 'BOB',
    definicionVersion: 'v1',
    variacionPeriodoAnterior: '50.00',
    serie: [{ periodo, valor: '-800.0000', definicionVersion: version }],
  } as unknown as IndicadorPublicado
  const salida = { periodo: '2026-11', indicadores: [indicador] } as unknown as SalidaTablero
  return tarjetas(salida, [{ ...FALTANTE, codigo }])[0]!.variacion
}

describe('importes con signo', () => {
  it('correcto: un faltante que baja muestra el importe anterior, no «50 % más»', () => {
    expect(conAnterior('DIFERENCIA_DE_CUSTODIA')).toBe('Período anterior: -Bs 800,00')
    expect(conAnterior('RESULTADO')).toBe('Período anterior: -Bs 800,00')
  })

  it('límite: los demás importes siguen con el porcentaje', () => {
    expect(conAnterior('SALDO_CARGADO')).toBe('50 % más que el período anterior')
  })

  it('límite: una cuenta en negativo se muestra solo cuando lo está', () => {
    const fondo = { codigo: 'NEGATIVO_FONDO', nombre: 'Fondo', grupo: 'g', soloSiHay: true as const }
    const con = (valor?: string) => tarjetas({ periodo: '2026-11', indicadores: valor ? [{ codigo: fondo.codigo, valor, unidad: 'BOB', definicionVersion: 'v1' }] : [] } as unknown as SalidaTablero, [fondo])
    expect(con('0.0000')).toEqual([])
    expect(con()).toEqual([])
    expect(con('-0.0100')).toMatchObject([{ valor: '-0.01', diferencia: 'negativo' }])
  })

  it('inválido: otra fórmula, o un mes sin publicar en el medio, no se comparan', () => {
    expect(conAnterior('DIFERENCIA_DE_CUSTODIA', 'v0')).toBe('Sin comparación con el período anterior')
    expect(conAnterior('DIFERENCIA_DE_CUSTODIA', 'v1', '2026-09')).toBe('Sin comparación con el período anterior')
  })
})
