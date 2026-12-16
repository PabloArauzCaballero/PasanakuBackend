import { describe, expect, it } from 'vitest'
import { diaLocal, historialDibujable } from './historial-de-despliegues'
import type { Despliegue } from './puertos'

const VENTANA = { desdeIso: '2026-12-01T12:00:00Z', hastaIso: '2026-12-03T12:00:00Z' }
const d = (id: string, servicio: string, terminadoIso: string | undefined, estado: Despliegue['estado']): Despliegue =>
  ({ id, servicio, version: 'abc1234', desplegadoEl: '-', desplegadoPor: 'auto', estado, terminadoIso })

describe('historialDibujable · barras por servicio y día y línea de tiempo', () => {
  it('correcto: una fila por servicio, ordenadas; barras apiladas por resultado y un punto por despliegue', () => {
    const h = historialDibujable([d('1', 'grupos', '2026-12-02T15:00:00Z', 'exitoso'), d('2', 'aportes', '2026-12-02T16:00:00Z', 'fallido'), d('3', 'aportes', '2026-12-02T17:00:00Z', 'exitoso')], VENTANA)
    expect(h.dias).toEqual(['2026-12-01', '2026-12-02', '2026-12-03'])
    expect(h.filas.map((f) => [f.servicio, f.total])).toEqual([['aportes', 2], ['grupos', 1]])
    expect(h.filas[0]?.barras[1]).toMatchObject({ exitosos: 1, fallidos: 1, cancelados: 0, total: 2 })
    expect(h.maximoPorDia).toBe(2)
    expect(h.puntos.find((p) => p.id === '1')?.posicion).toBeCloseTo(27 / 48)
  })

  it('límite: el día es el de La Paz (UTC-4): las 02:00 UTC del 2 todavía son el día 1; los bordes quedan dentro', () => {
    expect(diaLocal('2026-12-02T02:00:00Z')).toBe('2026-12-01')
    const h = historialDibujable([d('a', 'kong', VENTANA.desdeIso, 'cancelado'), d('b', 'kong', VENTANA.hastaIso, 'exitoso')], VENTANA)
    expect(h.puntos.map((p) => p.posicion)).toEqual([0, 1])
    expect(h.puntos[0]?.resultado).toBe('cancelado')
  })

  it('inválido: sin instante (fuente simulada) no se dibuja; sin despliegues no hay filas y el máximo no divide por cero', () => {
    const h = historialDibujable([d('x', 'aportes', undefined, 'exitoso')], VENTANA)
    expect(h.filas).toEqual([])
    expect(h.puntos).toEqual([])
    expect(h.maximoPorDia).toBe(1)
  })
})
