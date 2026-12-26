import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { PantallaDeMiCorreo } from './pantalla-de-mi-correo'

const GW = 'https://gateway.test/api/v1'
const BASE = `${GW}/sesion/correo`
const token = `x.${btoa(JSON.stringify({ permisos: [], rol: 'oficial', sub: 'op-1' })).replace(/=+$/, '')}.f`
const DESTINO = 'o***@ejemplo.test'
const PEDIDO = { verificacionId: 'c1000000-0000-4000-8000-0000000000c1', destinoEnmascarado: DESTINO, expiraEn: '2026-12-25T12:10:00Z' }

/** CU-194 · confirmar el correo al ingresar, contra el doble HTTP: aceptado, límite y error. */
describe('PantallaDeMiCorreo', () => {
  let fixture: ComponentFixture<PantallaDeMiCorreo>
  let http: HttpTestingController
  let el: HTMLElement
  let navegar: ReturnType<typeof vi.fn>

  const montar = (volverA: string | null = '/grupos') => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: GW },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(volverA ? { volverA } : {}) } } },
      ],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrirConToken(token)
    navegar = vi.fn(() => Promise.resolve(true))
    TestBed.inject(Router).navigateByUrl = navegar as unknown as Router['navigateByUrl']
    fixture = TestBed.createComponent(PantallaDeMiCorreo)
    fixture.detectChanges()
    el = fixture.nativeElement as HTMLElement
  }
  const pulsar = (texto: string) => {
    const boton = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes(texto))
    if (!boton) throw new Error(`no hay botón «${texto}»`)
    boton.click()
    fixture.detectChanges()
  }
  const escribirCodigo = (valor: string) => {
    const input = el.querySelector('input[autocomplete="one-time-code"]') as HTMLInputElement
    input.value = valor
    input.dispatchEvent(new Event('input'))
    fixture.detectChanges()
  }
  const enviar = () => {
    el.querySelector('form')!.dispatchEvent(new Event('submit'))
    fixture.detectChanges()
  }
  const pedirCodigo = () => {
    http.expectOne(BASE).flush({ confirmado: false, destinoEnmascarado: DESTINO })
    fixture.detectChanges()
    pulsar('Enviarme el código')
    http.expectOne(`${BASE}/codigo`).flush(PEDIDO, { status: 202, statusText: 'Accepted' })
    fixture.detectChanges()
  }
  const rechazar = (ruta: string, codigo: string) => {
    http.expectOne(`${BASE}/${ruta}`).flush({ codigo, mensaje: 'texto del backend' }, { status: 422, statusText: 'Unprocessable Entity' })
    fixture.detectChanges()
    expect(el.textContent).not.toContain('texto del backend')
  }

  beforeEach(() => TestBed.resetTestingModule())

  it('aceptado: pide el código, lo confirma y sigue a volverA', () => {
    montar()
    pedirCodigo()
    expect(el.textContent).toContain(DESTINO)
    escribirCodigo('123456')
    enviar()
    const confirmacion = http.expectOne(`${BASE}/confirmacion`)
    expect(confirmacion.request.body).toEqual({ verificacionId: PEDIDO.verificacionId, codigo: '123456' })
    confirmacion.flush({ confirmado: true })
    expect(navegar).toHaveBeenCalledWith('/grupos', { replaceUrl: true })
  })

  it('límite: antes de intentarlo no ofrece seguir sin confirmar', () => {
    montar()
    http.expectOne(BASE).flush({ confirmado: false, destinoEnmascarado: DESTINO })
    fixture.detectChanges()
    expect(el.textContent).not.toContain('Seguir y confirmarlo la próxima vez')
  })

  it('límite: volverA externo se ignora y un código incompleto no sale a la red', () => {
    montar('//malicioso.example')
    pedirCodigo()
    escribirCodigo('123')
    enviar()
    http.expectNone(`${BASE}/confirmacion`)
    expect(el.textContent).toContain('El código tiene 6 dígitos')
    pulsar('Seguir y confirmarlo la próxima vez')
    expect(navegar).toHaveBeenCalledWith('/tablero', { replaceUrl: true })
  })

  it('error: si el correo no sale lo dice, deja reintentar y deja seguir', () => {
    montar()
    http.expectOne(BASE).flush({ confirmado: false, destinoEnmascarado: DESTINO })
    fixture.detectChanges()
    pulsar('Enviarme el código')
    rechazar('codigo', 'AP-CU01-07')
    expect(el.querySelector('[role=alert]')?.textContent).toContain('No pudimos mandarte el correo')
    pulsar('Enviarme el código')
    http.expectOne(`${BASE}/codigo`)
    http.verify()
  })

  it('error: el código equivocado se marca en su campo, se puede pedir otro y no navega', () => {
    montar()
    pedirCodigo()
    escribirCodigo('000000')
    enviar()
    rechazar('confirmacion', 'AP-CU01-09')
    const input = el.querySelector('input[autocomplete="one-time-code"]') as HTMLInputElement
    expect(input.getAttribute('aria-invalid')).toBe('true')
    expect(navegar).not.toHaveBeenCalled()
    pulsar('Enviarme otro código')
    rechazar('codigo', 'AP-CU01-08')
    expect(el.textContent).toContain('Esperá un rato')
  })

  it('error: sin correo cargado explica a quién pedirlo y deja seguir', () => {
    montar()
    http.expectOne(BASE).flush({ confirmado: false, destinoEnmascarado: null })
    fixture.detectChanges()
    expect(el.textContent).toContain('no tiene un correo cargado')
    expect(el.textContent).not.toContain('Enviarme el código')
    pulsar('Seguir y confirmarlo la próxima vez')
    expect(navegar).toHaveBeenCalledWith('/grupos', { replaceUrl: true })
  })

  it('error: si no se puede leer el estado, entra', () => {
    montar()
    http.expectOne(BASE).flush({}, { status: 503, statusText: 'Service Unavailable' })
    expect(navegar).toHaveBeenCalledWith('/grupos', { replaceUrl: true })
  })
})
