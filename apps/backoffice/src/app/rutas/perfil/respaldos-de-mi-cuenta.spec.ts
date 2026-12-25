import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../nucleo/errores.interceptor'
import { GATEWAY } from '../../nucleo/gateway'
import { RespaldosDeMiCuenta } from './respaldos-de-mi-cuenta'

const RUTA = 'https://gw.test/sesion/factores/respaldo'

/** CU-195 · cuántos quedan y pedir otros con el código del autenticador. */
describe('RespaldosDeMiCuenta', () => {
  let fixture: ComponentFixture<RespaldosDeMiCuenta>
  let http: HttpTestingController
  let el: HTMLElement

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.test' }],
    })
    http = TestBed.inject(HttpTestingController)
    fixture = TestBed.createComponent(RespaldosDeMiCuenta)
    el = fixture.nativeElement as HTMLElement
  })

  const pulsar = (texto: string) => {
    Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texto))!.click()
    fixture.detectChanges()
  }
  const codigo = (valor: string) => {
    const i = el.querySelector<HTMLInputElement>('input[autocomplete="one-time-code"]')!
    i.value = valor; i.dispatchEvent(new Event('input')); fixture.detectChanges()
    el.querySelector('form')!.dispatchEvent(new Event('submit')); fixture.detectChanges()
  }

  it('límite: con tres o menos avisa; con más, no', () => {
    fixture.componentRef.setInput('disponibles', 3); fixture.detectChanges()
    expect(el.textContent).toContain('Te quedan 3 códigos')
    expect(el.querySelector('ap-alerta')).not.toBeNull()
    fixture.componentRef.setInput('disponibles', 4); fixture.detectChanges()
    expect(el.querySelector('ap-alerta')).toBeNull()
  })

  it('correcto: pide otros, los muestra una vez y al terminar los suelta', () => {
    fixture.componentRef.setInput('disponibles', 1); fixture.detectChanges()
    pulsar('Pedir códigos nuevos')
    expect(el.textContent).not.toContain('Usar un código de respaldo')
    codigo('123456')
    const pedido = http.expectOne(RUTA)
    expect(pedido.request.body).toEqual({ codigo: '123456' })
    pedido.flush({ codigos: ['0000-1111-2222-3333-4444-5555'] }, { status: 201, statusText: 'Created' })
    fixture.detectChanges()
    expect(el.textContent).toContain('0000-1111-2222-3333-4444-5555')
    const casilla = el.querySelector<HTMLInputElement>('input[type="checkbox"]')!
    casilla.checked = true; casilla.dispatchEvent(new Event('change')); fixture.detectChanges()
    pulsar('Terminar')
    expect(el.textContent).not.toContain('0000-1111')
  })

  it('error: un código que no coincide queda en su campo', () => {
    fixture.detectChanges()
    pulsar('Pedir códigos nuevos')
    codigo('000000')
    http.expectOne(RUTA).flush({ codigo: 'AP-CU04-04' }, { status: 422, statusText: 'x' })
    fixture.detectChanges()
    expect(el.querySelector('input[autocomplete="one-time-code"]')!.getAttribute('aria-invalid')).toBe('true')
  })
})
