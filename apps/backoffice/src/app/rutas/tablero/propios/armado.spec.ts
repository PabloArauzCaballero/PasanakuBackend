import { describe, expect, it } from 'vitest'
import type { IndicadorDisponible, Tablero } from 'clientes/angular/auditoria'
import type { Tarjeta } from '../dominio/indicadores'
import { agregar, comoSeArmo, conForma, faltas, LARGO_DEL_NOMBRE, mover, noLosVe, nombreDe, quitar, soloParaEl, TARJETAS_POR_TABLERO, type Borrador } from './armado'

const vacio: Borrador = { nombre: 'Lunes', granularidad: 'MES', tarjetas: [] }
const con = (...codigos: string[]) => codigos.reduce(agregar, vacio)
const orden = (b: Borrador) => b.tarjetas.map((t) => t.codigo)

describe('armar un tablero', () => {
  it('correcto: agrega al final, mueve, cambia el gráfico y quita', () => {
    const b = con('A', 'B', 'C')
    expect(orden(mover(b, 'C', -1))).toEqual(['A', 'C', 'B'])
    expect(orden(mover(b, 'A', 1))).toEqual(['B', 'A', 'C'])
    expect(conForma(b, 'B', 'BARRAS').tarjetas[1]).toEqual({ codigo: 'B', forma: 'BARRAS' })
    expect(orden(quitar(b, 'B'))).toEqual(['A', 'C'])
    expect(orden(b)).toEqual(['A', 'B', 'C'])
  })

  it('límite: en las puntas no se mueve, no se repite y no pasa del máximo', () => {
    const b = con('A', 'B')
    expect(mover(b, 'A', -1)).toBe(b)
    expect(mover(b, 'B', 1)).toBe(b)
    expect(agregar(b, 'A')).toBe(b)
    const lleno = con(...Array.from({ length: TARJETAS_POR_TABLERO }, (_, i) => `I${i}`))
    expect(agregar(lleno, 'OTRO')).toBe(lleno)
  })

  it('inválido: sin nombre o sin indicadores dice qué falta', () => {
    expect(faltas({ ...vacio, nombre: '   ' })).toEqual({ nombre: expect.any(String), tarjetas: expect.any(String) })
    expect(faltas({ ...con('A'), nombre: 'x'.repeat(61) })).toEqual({ nombre: expect.stringContaining('60') })
    expect(faltas(con('A'))).toEqual({})
  })

  it('límite: un indicador sin nombre propio se lee por su código', () => {
    expect(nombreDe('SALDO_CARGADO')).toBe('Saldo cargado')
    expect(nombreDe('ALGO_NUEVO')).toBe('Algo nuevo')
  })
})

describe('ver y compartir un tablero', () => {
  const tablero = { tarjetas: [{ codigo: 'TASA_MORA', forma: 'TABLA', sinPermiso: true }, { codigo: 'GRUPOS_NUEVOS', forma: 'BARRAS', sinPermiso: false }] } as Tablero

  it('correcto: respeta el orden y la forma; lo que no puede ver queda en su lugar y sin valor', () => {
    const calculada: Tarjeta = { codigo: 'GRUPOS_NUEVOS', nombre: 'Grupos nuevos', grupo: 'g', estado: 'valor', texto: '3' }
    expect(comoSeArmo(tablero, [calculada], 'g')).toEqual([
      { codigo: 'TASA_MORA', nombre: 'Tasa de mora', grupo: 'g', estado: 'sinPermiso' },
      { ...calculada, forma: 'BARRAS' },
    ])
  })

  it('correcto: dice qué no ve cada área; uno que ya no está disponible cuenta como que no', () => {
    const disponibles = [{ codigo: 'GRUPOS_NUEVOS', familia: 'NEGOCIO', formula: 'x', areas: ['COMERCIAL'] }] as IndicadorDisponible[]
    expect(noLosVe('COMERCIAL', tablero, disponibles)).toEqual(['Tasa de mora'])
    expect(noLosVe('FINANCIERO', tablero, disponibles)).toEqual(['Tasa de mora', 'Grupos nuevos'])
  })

  it('la copia para un área: correcto, solo lo que ve; límite, el nombre entra sin partir un emoji; inválido, sin ninguna no hay copia', () => {
    const disponibles = [{ codigo: 'GRUPOS_NUEVOS', familia: 'NEGOCIO', formula: 'x', areas: ['COMERCIAL'] }] as IndicadorDisponible[]
    const mio = { ...tablero, nombre: 'Mis lunes', granularidad: 'MES' } as Tablero
    expect(soloParaEl('COMERCIAL', mio, disponibles)).toEqual({ nombre: 'Mis lunes · Área comercial', granularidad: 'MES', tarjetas: [{ codigo: 'GRUPOS_NUEVOS', forma: 'BARRAS' }] })
    const largo = soloParaEl('COMERCIAL', { ...mio, nombre: 'a'.repeat(42) + '📊📊' } as Tablero, disponibles)!
    expect(largo.nombre).toBe('a'.repeat(42) + ' · Área comercial')
    expect(largo.nombre.length).toBeLessThanOrEqual(LARGO_DEL_NOMBRE)
    expect(soloParaEl('SISTEMAS', mio, disponibles)).toBeUndefined()
  })
})
