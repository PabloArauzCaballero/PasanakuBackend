import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { MesaDeEntrega } from './mesa-de-entrega'
import { PasoFondeo } from './paso-fondeo'
import { PasoOrden } from './paso-orden'

/** Accesibilidad (axe, [UI contra HTTP simulado], datos sintéticos) de la mesa de entrega: inicial, errores por campo y resultado. */
const GW = 'http://gw/api/v1'
const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const d = (monto: string) => ({ monto, moneda: 'BOB' })

describe('Mesa de entrega · accesibilidad (axe, [UI contra HTTP simulado])', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['ENTREGA_EJECUTAR'], 'TESORERIA', U(1))
  })

  it('sin violaciones en la mesa recién abierta (paso 1)', async () => {
    const f = TestBed.createComponent(MesaDeEntrega)
    f.detectChanges()
    await f.whenStable()
    expect((await axe(f.nativeElement as HTMLElement)).violations).toEqual([])
  })

  it('sin violaciones con los errores por campo del fondeo', async () => {
    const f = TestBed.createComponent(PasoFondeo)
    f.detectChanges()
    ;(f.componentInstance as unknown as Record<string, () => void>)['revisar']!()
    f.detectChanges()
    await f.whenStable()
    expect((await axe(f.nativeElement as HTMLElement)).violations).toEqual([])
  })

  it('sin violaciones con el detalle del fondeo', async () => {
    const f = TestBed.createComponent(PasoFondeo)
    f.detectChanges()
    ;(f.componentInstance as unknown as Record<string, () => void>)['fondear']!()
    http.expectOne(`${GW}/entregas/pozo-completo`).flush({ entregaId: U(9), fondeoId: U(8), estado: 'CON_PENDIENTE', pozo: d('1200.00'), confirmado: d('1050.00'), cubiertoMutual: d('0.00'), cubiertoEmpresa: d('0.00'), pendiente: d('150.00'), esNuevo: true })
    f.detectChanges()
    await f.whenStable()
    expect((await axe(f.nativeElement as HTMLElement)).violations).toEqual([])
  })

  it('sin violaciones en la orden con el aviso de separación de funciones', async () => {
    const f = TestBed.createComponent(PasoOrden)
    f.componentRef.setInput('autorizadaPor', U(1))
    f.detectChanges()
    await f.whenStable()
    expect((await axe(f.nativeElement as HTMLElement)).violations).toEqual([])
  })
})
