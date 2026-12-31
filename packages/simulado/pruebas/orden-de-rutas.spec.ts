import { describe, expect, it } from 'vitest'
import { literalesPrimero } from '../scripts/orden-de-rutas.mjs'

const orden = (...rutas: string[]) => Object.keys(literalesPrimero(Object.fromEntries(rutas.map((r) => [r, r]))))

describe('literalesPrimero: la ruta literal gana a la que lleva parametro', () => {
  it('correcto: fichas-pendientes queda antes que {id}', () => {
    expect(orden('/usuarios-internos/{id}', '/usuarios-internos/fichas-pendientes')).toEqual(['/usuarios-internos/fichas-pendientes', '/usuarios-internos/{id}'])
  })
  it('limite: compara tramo por tramo y no pierde ninguna', () => {
    expect(orden('/a/{id}/b', '/a/x/{id}', '/a/x/b')).toEqual(['/a/x/b', '/a/x/{id}', '/a/{id}/b'])
  })
  it('limite: entre rutas de la misma forma conserva el orden del contrato', () => {
    expect(orden('/z', '/a', '/m')).toEqual(['/z', '/a', '/m'])
  })
})
