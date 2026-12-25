import { IndicadorFamiliaEnum, IndicadorSinValorMotivoEnum, SalidaTableroDimensionEnum } from 'clientes/angular/auditoria'
import { describe, expect, it } from 'vitest'
import { ESPERADOS_FINANCIERO, tarjetas, type IndicadorPublicado, type SalidaTablero } from './indicadores'

const indicador = (codigo: string, extra: Partial<IndicadorPublicado> = {}): IndicadorPublicado => ({
  codigo,
  nombre: codigo,
  valor: '1500.0000',
  unidad: 'BOB',
  familia: IndicadorFamiliaEnum.Finanzas,
  duenoFamilia: 'Tesorería',
  definicionVersion: 'v1',
  suprimidoPorPrivacidad: false,
  casos: 6,
  minimoCasos: 5,
  calculadoEn: '2026-10-16T06:15:00Z',
  ...extra,
})

const salida = (...indicadores: IndicadorPublicado[]): SalidaTablero => ({
  periodo: '2026-09',
  provisorio: false,
  dimension: SalidaTableroDimensionEnum.Global,
  indicadores,
})

describe('tarjetas sin cifra: retiradas y ocultas', () => {
  it('límite: un día cuyas operaciones se reversaron no tiene valor, y dice que antes lo tuvo', () => {
    const sinValor = [{ codigo: 'SALDO_CARGADO', motivo: IndicadorSinValorMotivoEnum.SinDatos, calculadoEn: '2026-12-01T06:15:00Z', corregido: true }]
    const [t] = tarjetas({ ...salida(), sinValor }, ESPERADOS_FINANCIERO.filter((e) => e.codigo === 'SALDO_CARGADO'))
    expect(t).toMatchObject({ estado: 'sinDatos', motivo: 'SIN_DATOS', corregido: true })
  })

  it('límite: dos monedas ocultas se distinguen', () => {
    const oculta = (unidad: string) => indicador('SALDO_CARGADO', { suprimidoPorPrivacidad: true, valor: undefined, unidad })
    const t = tarjetas(salida(oculta('BOB'), oculta('USD')), ESPERADOS_FINANCIERO.filter((e) => e.codigo === 'SALDO_CARGADO'))
    expect(t.map((k) => [k.estado, k.moneda])).toEqual([['suprimido', 'BOB'], ['suprimido', 'USD']])
  })
})
