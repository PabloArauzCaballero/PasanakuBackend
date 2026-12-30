import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { ApiDeRendiciones } from '../dominio/api-de-rendiciones'

describe('reintento manual de una rendición', () => {
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw' }],
    })
  })

  it('tras un corte sale con la misma clave; tras una respuesta, con otra', () => {
    const api = TestBed.inject(ApiDeRendiciones)
    const http = TestBed.inject(HttpTestingController)
    const enviar = () => {
      api.rendir({ motivo: 'Visita' }).subscribe({ error: () => undefined })
      return http.expectOne('http://gw/erp/rendiciones')
    }
    const primero = enviar()
    primero.error(new ProgressEvent('corte'))
    const segundo = enviar()
    expect(segundo.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(segundo.request.headers.get('Idempotency-Key')).toBe(primero.request.headers.get('Idempotency-Key'))
    segundo.flush({ rendicionId: 'r-1' })
    expect(enviar().request.headers.get('Idempotency-Key')).not.toBe(segundo.request.headers.get('Idempotency-Key'))
  })
})
