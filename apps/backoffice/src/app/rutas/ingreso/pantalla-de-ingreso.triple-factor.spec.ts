import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { Router, provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../nucleo/gateway'
import { erroresInterceptor } from '../../nucleo/errores.interceptor'
import { Sesion } from '../../nucleo/sesion'
import { PantallaDeIngreso } from './pantalla-de-ingreso'

const GW = 'https://gateway.test/api/v1'

/** Synthetic HTTP responses: validates the UI contract, not the identity service. */
describe('ingreso de SUPER_ADMIN · correo y autenticador', () => {
  let fixture: ComponentFixture<PantallaDeIngreso>
  let http: HttpTestingController
  let el: HTMLElement

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]),
      provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    TestBed.inject(Router).navigateByUrl = vi.fn(() => Promise.resolve(true))
    http = TestBed.inject(HttpTestingController)
    fixture = TestBed.createComponent(PantallaDeIngreso)
    fixture.detectChanges()
    el = fixture.nativeElement as HTMLElement
  })

  function escribir(selector: string, valor: string): void {
    const campo = el.querySelector<HTMLInputElement>(selector)
    if (!campo) throw new Error(`Missing field: ${selector}`)
    campo.value = valor; campo.dispatchEvent(new Event('input')); fixture.detectChanges()
  }

  function enviar(): void {
    el.querySelector('form')?.dispatchEvent(new Event('submit')); fixture.detectChanges()
  }

  function abrirTriple(): void {
    escribir('input[autocomplete="username"]', 'superadmin@example.test')
    escribir('input[type="password"]', 'clave-sintetica')
    enviar()
    http.expectOne(`${GW}/sesiones`).flush({ codigo: 'AP-CU04-13' }, { status: 422, statusText: 'Unprocessable Entity' })
    fixture.detectChanges()
  }

  it('pide ambos códigos y no crea una sesión con solo la contraseña', () => {
    abrirTriple()
    expect(el.querySelectorAll('ap-campo-otp')).toHaveLength(2)
    expect(el.textContent).toContain('Código del correo')
    expect(el.textContent).toContain('Código del autenticador')
    expect(TestBed.inject(Sesion).abierta()).toBe(false)
  })

  it('no envía el TOTP mientras falta el código del correo', () => {
    abrirTriple()
    escribir('ap-campo-otp:last-of-type input', '654321')
    http.expectNone(`${GW}/sesiones`)
    expect(el.textContent).toContain('Completá los 6 dígitos del correo')
  })

  it('manda los códigos en campos distintos y abre sesión solo con token del servidor', () => {
    abrirTriple()
    escribir('ap-campo-otp:first-of-type input', '123456')
    escribir('ap-campo-otp:last-of-type input', '654321')
    const pedido = http.expectOne(`${GW}/sesiones`)
    expect(pedido.request.body.codigoCorreo).toBe('123456')
    expect(pedido.request.body.factor).toEqual({ tipo: 'TOTP', valor: '654321' })
    expect(TestBed.inject(Sesion).abierta()).toBe(false)
    const tokenAcceso = `x.${btoa(JSON.stringify({ sub: 'sintetico', rol: 'SUPER_ADMIN', permisos: [] }))}.f`
    pedido.flush({ tokenAcceso, requiereFactorAdicional: false })
    expect(TestBed.inject(Sesion).abierta()).toBe(true)
    http.verify()
  })

  it('reenvía solicitando un desafío nuevo sin reutilizar códigos anteriores', () => {
    abrirTriple()
    const reenviar = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Enviar otro código'))
    reenviar?.click(); fixture.detectChanges()
    const pedido = http.expectOne(`${GW}/sesiones`)
    expect(pedido.request.body.codigoCorreo).toBeUndefined()
    expect(pedido.request.body.factor).toBeUndefined()
    pedido.flush({ codigo: 'AP-CU04-13' }, { status: 422, statusText: 'Unprocessable Entity' })
    expect(TestBed.inject(Sesion).abierta()).toBe(false)
  })

  it('D39: si el servidor anuncia correo muestra un campo con ese origen', () => {
    escribir('input[autocomplete="username"]', 'operador@example.test')
    escribir('input[type="password"]', 'clave-sintetica'); enviar()
    http.expectOne(`${GW}/sesiones`).flush({ codigo: 'AP-CU04-10' }, { status: 422, statusText: 'Unprocessable Entity' })
    fixture.detectChanges()
    expect(el.querySelectorAll('ap-campo-otp')).toHaveLength(1)
    expect(el.querySelector('ap-campo-otp label')?.textContent).toBe('Código del correo')
  })
})
