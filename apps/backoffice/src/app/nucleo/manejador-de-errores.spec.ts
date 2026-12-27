import { ErrorHandler, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ENVIO_DE_ERRORES, proveerManejadorDeErrores } from './manejador-de-errores'

describe('ManejadorDeErrores', () => {
  const enviar = vi.fn()
  let consola: ReturnType<typeof vi.spyOn>

  beforeEach(() => {
    vi.useFakeTimers()
    consola = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    enviar.mockReset()
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), proveerManejadorDeErrores(), { provide: ENVIO_DE_ERRORES, useValue: enviar }] })
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
  })

  it('registra el error sin su mensaje y lo sigue mostrando en la consola', () => {
    TestBed.inject(ErrorHandler).handleError(new RangeError('Ana Prueba, 4821934'))
    vi.runAllTimers()
    expect(consola).toHaveBeenCalled()
    expect(enviar).toHaveBeenCalledOnce()
    expect(enviar.mock.calls[0]![0]).toMatchObject({ superficie: 'BACKOFFICE', tipo: 'RangeError', veces: 1 })
    expect(JSON.stringify(enviar.mock.calls[0]![0])).not.toMatch(/Ana|4821934/)
  })

  it('si el envío falla, no lanza ni se registra a sí mismo', () => {
    enviar.mockImplementation(() => { throw new Error('caído') })
    const manejador = TestBed.inject(ErrorHandler)
    expect(() => { manejador.handleError(new Error('x')); vi.runAllTimers() }).not.toThrow()
    expect(enviar).toHaveBeenCalledOnce()
  })
})
