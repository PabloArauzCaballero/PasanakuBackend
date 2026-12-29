import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { ejemploDe } from '@aportaya/simulado'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../nucleo/gateway'
import { erroresInterceptor } from '../nucleo/errores.interceptor'
import { SimuladorDeCostos } from './simulador-de-costos'

/** Accesibilidad bloqueante en el simulador de costos: formulario con etiquetas, foco y resultado anunciado. */
describe('SimuladorDeCostos · accesibilidad', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
    })
    http = TestBed.inject(HttpTestingController)
  })

  it('el formulario vacío no tiene violaciones serias', async () => {
    const fixture = TestBed.createComponent(SimuladorDeCostos)
    fixture.detectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('el resultado tampoco', async () => {
    const fixture = TestBed.createComponent(SimuladorDeCostos)
    fixture.detectChanges()
    const monto = fixture.nativeElement.querySelector('#monto') as HTMLInputElement
    monto.value = '5000'
    monto.dispatchEvent(new Event('input'))
    ;(fixture.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'))
    fixture.detectChanges()
    http.expectOne(() => true).flush(ejemploDe('tarifas', 'consultarCostoDeOperacion', 'ok').cuerpo as object)
    await fixture.whenStable()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('el error del campo y el «no pudimos» tampoco', async () => {
    const fixture = TestBed.createComponent(SimuladorDeCostos)
    fixture.detectChanges()
    const enviar = () => {
      ;(fixture.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'))
      fixture.detectChanges()
    }
    enviar()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    const monto = fixture.nativeElement.querySelector('#monto') as HTMLInputElement
    monto.value = '5000'
    monto.dispatchEvent(new Event('input'))
    enviar()
    http.expectOne(() => true).flush({}, { status: 503, statusText: 'x' })
    await fixture.whenStable()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
