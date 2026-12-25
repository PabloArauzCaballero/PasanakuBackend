import type { NavigationError } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { alFallarLaNavegacion } from './version-nueva'

const fallo = (error: unknown) => ({ url: '/destino?x=1', error }) as NavigationError
const ventana = () => ({ sessionStorage, location: { assign: vi.fn() } }) as unknown as Window

describe('alFallarLaNavegacion', () => {
  beforeEach(() => sessionStorage.clear())

  it('si el código de la sección ya no está, recarga en la sección pedida, una sola vez', () => {
    const w = ventana()
    const e = fallo(new TypeError('Failed to fetch dynamically imported module: /chunk-aaaaaaaa.js'))
    alFallarLaNavegacion(e, w)
    alFallarLaNavegacion(e, w)
    expect(w.location.assign).toHaveBeenCalledExactlyOnceWith('/destino?x=1')
  })

  it('otro fallo de navegación no recarga nada', () => {
    const w = ventana()
    alFallarLaNavegacion(fallo(new Error('x is not a function')), w)
    expect(w.location.assign).not.toHaveBeenCalled()
  })
})
