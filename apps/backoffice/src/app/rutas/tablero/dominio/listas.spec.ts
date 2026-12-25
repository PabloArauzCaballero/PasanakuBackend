import { describe, expect, it } from 'vitest'
import { ESPERADOS_COMERCIAL, ESPERADOS_FINANCIERO, ESPERADOS_SISTEMAS } from './catalogo-de-tableros'
import { CON_LISTA, listaDe } from './listas'

const con = (...permisos: string[]) => ({ puede: (p: string) => permisos.includes(p), rol: () => 'OPERADOR' })
const todos = { puede: () => true, rol: () => 'OPERADOR' }

describe('la lista detrás de un indicador', () => {
  it('correcto: con los permisos de la pantalla, lleva a ella con su nombre', () => {
    expect(listaDe('SALDO_CARGADO', con('ver:operacion', 'RECARGA_VER'))).toEqual({ ruta: '/operacion/recargas', texto: 'Recargas de saldo' })
  })

  it('rechaza: ver el tablero no alcanza, ni la mitad de los permisos', () => {
    expect(listaDe('SALDO_CARGADO', con('TABLERO_FINANCIERO_VER'))).toBeUndefined()
    expect(listaDe('SALDO_CARGADO', con('TABLERO_FINANCIERO_VER', 'ver:operacion'))).toBeUndefined()
    expect(listaDe('SALDO_CARGADO', con('RECARGA_VER'))).toBeUndefined()
  })

  it('límite: si no puede abrir la primera, ofrece la otra', () => {
    expect(listaDe('ENTREGAS_PENDIENTES', con('ver:operacion', 'ENTREGA_AUTORIZAR'))?.ruta).toBe('/operacion/entregas')
    expect(listaDe('ENTREGAS_PENDIENTES', con('ver:operacion', 'AUDITORIA_LEER'))?.ruta).toBe('/operacion/desembolsos')
  })

  it('un indicador sin lista propia no ofrece una parecida', () => {
    expect(listaDe('DINERO_EN_MORA', todos)).toBeUndefined()
  })

  it('cada código con lista existe en un tablero, y su ruta, en el menú', () => {
    const delTablero = new Set([...ESPERADOS_FINANCIERO, ...ESPERADOS_COMERCIAL, ...ESPERADOS_SISTEMAS].map((e) => e.codigo))
    expect(CON_LISTA.filter((c) => !delTablero.has(c) || !listaDe(c, todos))).toEqual([])
  })
})
