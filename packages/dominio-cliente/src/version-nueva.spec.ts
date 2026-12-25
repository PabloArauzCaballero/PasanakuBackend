import { describe, expect, it, vi } from 'vitest'
import { ENTRE_RECARGAS_MS, esCodigoQueYaNoEsta, recargarPorVersionNueva } from './version-nueva'

const almacenEnMemoria = () => {
  const m = new Map<string, string>()
  return { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v) }
}

describe('esCodigoQueYaNoEsta', () => {
  it.each([
    'Failed to fetch dynamically imported module: https://x/chunk-aaaaaaaa.js',
    'error loading dynamically imported module: https://x/chunk-aaaaaaaa.js',
    'Importing a module script failed.',
  ])('reconoce el aviso del navegador: %s', (m) => expect(esCodigoQueYaNoEsta(new TypeError(m))).toBe(true))

  it.each([new TypeError('Failed to fetch'), new Error('x is not a function'), undefined, null, { message: 1 }])(
    'no confunde otro fallo con una versión nueva',
    (e) => expect(esCodigoQueYaNoEsta(e)).toBe(false),
  )
})

describe('recargarPorVersionNueva', () => {
  it('recarga en el destino que la persona pidió', () => {
    const ir = vi.fn()
    expect(recargarPorVersionNueva('/sistemas/outbox', almacenEnMemoria(), 1000, ir)).toBe(true)
    expect(ir).toHaveBeenCalledExactlyOnceWith('/sistemas/outbox')
  })

  it('si vuelve a fallar enseguida, no entra en un bucle; pasado el plazo, sí vuelve a probar', () => {
    const [ir, almacen] = [vi.fn(), almacenEnMemoria()]
    recargarPorVersionNueva('/a', almacen, 1000, ir)
    expect(recargarPorVersionNueva('/a', almacen, 1000 + ENTRE_RECARGAS_MS - 1, ir)).toBe(false)
    expect(ir).toHaveBeenCalledTimes(1)
    expect(recargarPorVersionNueva('/a', almacen, 1000 + ENTRE_RECARGAS_MS, ir)).toBe(true)
  })

  it('sin almacén, o con el almacén bloqueado, no recarga', () => {
    const ir = vi.fn()
    const bloqueado = { getItem: () => { throw new Error('SecurityError') }, setItem: () => undefined }
    expect(recargarPorVersionNueva('/a', undefined, 1, ir)).toBe(false)
    expect(recargarPorVersionNueva('/a', bloqueado, 1, ir)).toBe(false)
    expect(ir).not.toHaveBeenCalled()
  })
})
