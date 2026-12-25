import { describe, expect, it } from 'vitest'
import { haceCuanto } from './antiguedad'

describe('cuánto lleva esperando un pedido', () => {
  const pedido = '2026-12-20T12:00:00Z'
  it.each([
    ['2026-12-20T11:59:00Z', 'hace menos de una hora'], // el reloj de la máquina puede ir atrás
    ['2026-12-20T12:59:59Z', 'hace menos de una hora'],
    ['2026-12-20T13:00:00Z', 'hace 1 hora'],
    ['2026-12-21T11:59:59Z', 'hace 23 horas'],
    ['2026-12-21T12:00:00Z', 'hace 1 día'],
    ['2026-12-27T12:00:00Z', 'hace 7 días'],
  ])('a las %s dice «%s»', (ahora, dice) => expect(haceCuanto(pedido, new Date(ahora).getTime())).toBe(dice))
})
