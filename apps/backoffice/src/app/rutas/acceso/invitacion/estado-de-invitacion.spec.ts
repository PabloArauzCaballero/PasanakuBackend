import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { EstadoDeInvitacion } from './estado-de-invitacion'

const URL_INVITACION = 'https://gw.test/usuarios-internos/u-1/invitacion'

/** CU-197 · Estado de la invitación y reenvío en la ficha del operador. */
describe('EstadoDeInvitacion', () => {
  let fixture: ComponentFixture<EstadoDeInvitacion>
  let http: HttpTestingController
  let el: HTMLElement

  const montar = async (gestiona: boolean, estado: object | number) => {
    fixture.componentRef.setInput('usuarioId', 'u-1')
    fixture.componentRef.setInput('gestiona', gestiona)
    fixture.detectChanges()
    const pedido = http.expectOne(URL_INVITACION)
    if (typeof estado === 'number') pedido.flush({}, { status: estado, statusText: 'error' })
    else pedido.flush(estado)
    await fixture.whenStable()
    fixture.detectChanges()
  }
  const boton = (texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.test' }],
    })
    http = TestBed.inject(HttpTestingController)
    fixture = TestBed.createComponent(EstadoDeInvitacion)
    el = fixture.nativeElement as HTMLElement
  })

  it('correcto: si no salió lo dice, y reenviar con motivo actualiza el estado', async () => {
    await montar(true, { estado: 'SIN_CONFIRMAR', destinoEnmascarado: 'o***@example.com', puedeReenviar: true })
    expect(el.textContent).toContain('No salió')
    boton('Mandar otra invitación')!.click()
    fixture.detectChanges()
    boton('Mandar')!.click()
    fixture.detectChanges()
    http.expectNone(URL_INVITACION)
    expect(el.textContent).toContain('Escribí el motivo')
    const motivo = el.querySelector('textarea')!
    motivo.value = 'No le llegó'; motivo.dispatchEvent(new Event('input')); fixture.detectChanges()
    boton('Mandar')!.click()
    const pedido = http.expectOne({ url: URL_INVITACION, method: 'POST' })
    expect(pedido.request.body).toEqual({ motivo: 'No le llegó' })
    pedido.flush({ estado: 'ENVIADA', puedeReenviar: false, reenviarDesde: '2026-12-25T12:05:00Z' })
    fixture.detectChanges()
    expect(el.textContent).toContain('Enviada')
    expect(boton('Mandar otra invitación')!.disabled).toBe(true)
  })

  it('límite: quien solo lee ve el estado y no el botón', async () => {
    await montar(false, { estado: 'ENVIADA', puedeReenviar: true })
    expect(el.textContent).toContain('Enviada')
    expect(boton('Mandar otra invitación')).toBeUndefined()
  })

  it('error: sin respuesta ofrece reintentar', async () => {
    await montar(true, 503)
    expect(el.textContent).toContain('No pudimos ver el estado de la invitación.')
  })

  it('error: el servidor rechaza por la espera y el diálogo queda abierto con lo escrito', async () => {
    await montar(true, { estado: 'VENCIDA', puedeReenviar: true })
    boton('Mandar otra invitación')!.click()
    fixture.detectChanges()
    const motivo = el.querySelector('textarea')!
    motivo.value = 'Se le venció'; motivo.dispatchEvent(new Event('input')); fixture.detectChanges()
    boton('Mandar')!.click()
    http.expectOne({ url: URL_INVITACION, method: 'POST' }).flush({ codigo: 'AP-CU08-18' }, { status: 422, statusText: 'x' })
    fixture.detectChanges()
    expect(el.textContent).toContain('Esperá antes de mandar otra')
    expect(el.querySelector('textarea')!.value).toBe('Se le venció')
  })
})
