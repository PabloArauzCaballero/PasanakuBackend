import { describe, expect, it } from 'vitest'
import { recursoDelPedido } from './recurso-del-pedido'

const PROVEEDOR = '00000000-0000-4000-8000-000000000001'

describe('recursoDelPedido', () => {
  it('contrato: los mismos tres valores que calcula notificaciones (RecursoDelPedidoTest)', () => {
    expect(recursoDelPedido(PROVEEDOR, 'ENCENDER')).toBe('250ff27d-7905-8a03-b491-741ef24002c5')
    expect(recursoDelPedido(PROVEEDOR, 'APAGAR')).toBe('a6085e9a-156f-89a6-a958-f273463442bb')
    expect(recursoDelPedido(PROVEEDOR, 'PRIORIDAD', 12)).toBe('d6b2ef48-a0ab-8d55-aa39-d3c1e7fde7b7')
  })
})
