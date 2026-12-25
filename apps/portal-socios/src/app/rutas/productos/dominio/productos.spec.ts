import { describe, expect, it } from 'vitest'
import { accionesDe } from './productos'

type Producto = Parameters<typeof accionesDe>[0]
const producto = (estado: string, estadoModeracion: string) => ({ estado, estadoModeracion }) as unknown as Producto
const bloqueoDe = (p: Producto, accion: string) => accionesDe(p).find((a) => a.accion === accion)?.bloqueo

describe('qué se puede hacer con un producto', () => {
  it('corregido y en revisión: no se reanuda, y dice por qué', () => {
    expect(bloqueoDe(producto('PAUSADA', 'EN_REVISION'), 'REANUDAR')).toBe('Moderación todavía lo está revisando.')
  })

  it('rechazado: dice que hay que corregirlo', () => {
    expect(bloqueoDe(producto('PAUSADA', 'RECHAZADA'), 'REANUDAR')).toContain('corregilo')
  })

  it('aprobado: se reanuda y se publica sin bloqueo; retirar nunca se bloquea', () => {
    expect(bloqueoDe(producto('PAUSADA', 'APROBADA'), 'REANUDAR')).toBeUndefined()
    expect(bloqueoDe(producto('BORRADOR', 'APROBADA'), 'PUBLICAR')).toBeUndefined()
    expect(bloqueoDe(producto('PAUSADA', 'EN_REVISION'), 'RETIRAR')).toBeUndefined()
  })
})
