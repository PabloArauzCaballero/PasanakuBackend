import { describe, expect, it } from 'vitest'
import { RegistroDeVersiones } from './versiones'

describe('RegistroDeVersiones · dedupe por (conversación, versión)', () => {
  it('aplica la versión siguiente a la local', () => {
    const r = new RegistroDeVersiones()
    r.conocer('c1', 40)
    expect(r.decidir('c1', 41)).toBe('APLICAR')
  })

  it('descarta un evento repetido o viejo (límite: version == local)', () => {
    const r = new RegistroDeVersiones()
    r.conocer('c1', 40)
    expect(r.decidir('c1', 40)).toBe('DESCARTAR')
    expect(r.decidir('c1', 12)).toBe('DESCARTAR')
  })

  it('detecta el hueco cuando llega local + 2', () => {
    const r = new RegistroDeVersiones()
    r.conocer('c1', 40)
    expect(r.decidir('c1', 42)).toBe('HUECO')
  })

  it('las conversaciones no se mezclan: la misma versión en otra conversación se aplica', () => {
    const r = new RegistroDeVersiones()
    r.conocer('c1', 40)
    r.conocer('c2', 0)
    expect(r.decidir('c2', 1)).toBe('APLICAR')
  })

  it('conocer nunca retrocede la versión local', () => {
    const r = new RegistroDeVersiones()
    r.conocer('c1', 40)
    r.conocer('c1', 3)
    expect(r.local('c1')).toBe(40)
  })

  it('reanudar manda como mucho 200 conversaciones (AP-CU153-04)', () => {
    const r = new RegistroDeVersiones()
    for (let i = 0; i < 250; i++) r.conocer(`c${i}`, i)
    expect(r.paraReanudar()).toHaveLength(200)
  })
})
