import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import type { NavigationError } from '@angular/router'
import { Avisos } from '@aportaya/ui/toast/toast'
import { of } from 'rxjs'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { alFallarLaNavegacion, IR_RECARGANDO, NO_ABRE, SERVIDOR_RESPONDE, SIN_CONEXION } from './version-nueva'

const FALTA = new TypeError('Failed to fetch dynamically imported module: /chunk-aaaaaaaa.js')

describe('alFallarLaNavegacion', () => {
  const ir = vi.fn()
  let conexion = true
  const fallar = (error: unknown) => TestBed.runInInjectionContext(() => alFallarLaNavegacion({ url: '/destino?x=1', error } as NavigationError))
  const aviso = () => TestBed.inject(Avisos).actual()

  beforeEach(() => {
    sessionStorage.clear()
    ir.mockReset()
    conexion = true
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), { provide: IR_RECARGANDO, useValue: ir }, { provide: SERVIDOR_RESPONDE, useValue: () => of(conexion) }],
    })
  })

  it('si el código de la sección ya no está, recarga en la sección pedida', () => {
    fallar(FALTA)
    expect(ir).toHaveBeenCalledExactlyOnceWith('/destino?x=1')
    expect(aviso()).toBeNull()
  })

  it('si enseguida vuelve a fallar, no entra en un bucle: lo dice', () => {
    fallar(FALTA)
    fallar(FALTA)
    expect(ir).toHaveBeenCalledTimes(1)
    expect(aviso()?.texto).toBe(NO_ABRE)
  })

  it('sin conexión no recarga: avisa una vez, y reintentar funciona cuando vuelve', () => {
    conexion = false
    fallar(FALTA)
    fallar(FALTA)
    expect(ir).not.toHaveBeenCalled()
    expect(aviso()?.texto).toBe(SIN_CONEXION)
    conexion = true
    aviso()!.accion!.alPulsar()
    expect(ir).toHaveBeenCalledExactlyOnceWith('/destino?x=1')
  })

  it('otro fallo de navegación no recarga ni avisa', () => {
    fallar(new Error('x is not a function'))
    expect(ir).not.toHaveBeenCalled()
    expect(aviso()).toBeNull()
  })
})
