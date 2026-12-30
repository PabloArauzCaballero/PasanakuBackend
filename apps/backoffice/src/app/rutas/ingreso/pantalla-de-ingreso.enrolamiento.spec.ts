import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../nucleo/gateway'
import { erroresInterceptor } from '../../nucleo/errores.interceptor'
import { Sesion } from '../../nucleo/sesion'
import { PantallaDeIngreso } from './pantalla-de-ingreso'

const GW = 'https://gateway.test/api/v1'
const PERMISO = 'permiso-sintetico-de-enrolamiento-0001'
// Semilla SINTÉTICA (vector de RFC 6238), no un secreto.
const FACTOR = { factorId: 'f1000000-0000-4000-8000-0000000000f1', semilla: 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ', uriOtpauth: 'otpauth://totp/AportaYa:SINT?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=AportaYa' }
const CODIGOS = ['0000-1111-2222-3333-4444-5555', '6666-7777-8888-9999-AAAA-BBBB']
const RECHAZO = { status: 422, statusText: 'Unprocessable Entity' }

/** CU-194 y CU-195 en el ingreso. Respuestas HTTP sintéticas: prueba la pantalla contra el contrato, no el servicio. */
describe('ingreso · primer autenticador y código de respaldo', () => {
  let fixture: ComponentFixture<PantallaDeIngreso>
  let http: HttpTestingController
  let el: HTMLElement

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]),
      provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
    fixture = TestBed.createComponent(PantallaDeIngreso)
    fixture.detectChanges()
    el = fixture.nativeElement as HTMLElement
  })

  const escribir = (selector: string, valor: string) => {
    const campo = el.querySelector<HTMLInputElement>(selector)
    if (!campo) throw new Error(`Falta el campo ${selector}`)
    campo.value = valor; campo.dispatchEvent(new Event('input')); fixture.detectChanges()
  }
  const enviar = () => { el.querySelector('form')?.dispatchEvent(new Event('submit')); fixture.detectChanges() }
  const boton = (texto: string) => {
    const b = Array.from(el.querySelectorAll('button')).find((x) => x.textContent?.includes(texto))
    if (!b) throw new Error(`Falta el botón ${texto}`)
    return b
  }
  const pulsar = (texto: string) => { boton(texto).click(); fixture.detectChanges() }
  const credencial = (codigo: string, detalle?: Record<string, unknown>) => {
    escribir('input[autocomplete="username"]', 'operador@example.test')
    escribir('input[type="password"]', 'clave-sintetica')
    enviar()
    http.expectOne(`${GW}/sesiones`).flush({ codigo, detalle }, RECHAZO)
    fixture.detectChanges()
  }
  const llegarAlQr = () => {
    credencial('AP-CU04-14')
    escribir('ap-campo-otp input', '123456')
    const pedido = http.expectOne(`${GW}/sesiones`)
    expect(pedido.request.body.codigoCorreo).toBe('123456')
    expect(pedido.request.body.factor).toBeUndefined()
    pedido.flush({ requiereFactorAdicional: true, dispositivoConfiable: false, enrolamiento: { token: PERMISO, venceEn: '2026-12-25T12:10:00Z' } })
    fixture.detectChanges()
    pulsar('Generar mi código QR')
    const qr = http.expectOne(`${GW}/cuenta/invitacion/factor`)
    expect(qr.request.body).toEqual({ token: PERMISO })
    qr.flush(FACTOR, { status: 201, statusText: 'Created' })
    fixture.detectChanges()
  }

  it('correcto: correo → QR y clave manual → confirmar → códigos una vez → vuelve al ingreso, sin abrir sesión', () => {
    llegarAlQr()
    expect(el.querySelector('ap-codigo-qr')).not.toBeNull()
    expect(el.textContent).toContain(FACTOR.semilla)
    escribir('input[autocomplete="one-time-code"]', '654321')
    enviar()
    const hecho = http.expectOne(`${GW}/cuenta/invitacion/completar`)
    expect(hecho.request.body).toEqual({ token: PERMISO, factorId: FACTOR.factorId, codigo: '654321' })
    hecho.flush({ alcance: 'ENROLAR', sesionesCerradas: 0, codigosDeRespaldo: CODIGOS })
    fixture.detectChanges()

    for (const c of CODIGOS) expect(el.textContent).toContain(c)
    expect(boton('Ingresar con mi autenticador').disabled).toBe(true)
    const casilla = el.querySelector<HTMLInputElement>('input[type="checkbox"]')!
    casilla.checked = true; casilla.dispatchEvent(new Event('change')); fixture.detectChanges()
    pulsar('Ingresar con mi autenticador')

    expect(el.textContent).not.toContain(CODIGOS[0])
    expect(el.textContent).toContain('Ingresá con tu clave y el código que muestra tu aplicación')
    expect(el.querySelector<HTMLInputElement>('input[type="password"]')!.value).toBe('')
    expect(TestBed.inject(Sesion).abierta()).toBe(false)
    http.verify()
  })

  it('límite: un código equivocado deja el QR a la vista y permite probar otro', () => {
    llegarAlQr()
    escribir('input[autocomplete="one-time-code"]', '000000')
    enviar()
    http.expectOne(`${GW}/cuenta/invitacion/completar`).flush({ codigo: 'AP-CU04-04' }, RECHAZO)
    fixture.detectChanges()
    expect(el.querySelector('ap-codigo-qr')).not.toBeNull()
    expect(el.querySelector('input[autocomplete="one-time-code"]')!.getAttribute('aria-invalid')).toBe('true')
  })

  it('error: con el permiso vencido explica qué pasó y vuelve a empezar', () => {
    llegarAlQr()
    escribir('input[autocomplete="one-time-code"]', '654321')
    enviar()
    http.expectOne(`${GW}/cuenta/invitacion/completar`).flush({ codigo: 'AP-CU09-04' }, RECHAZO)
    fixture.detectChanges()
    expect(el.textContent).toContain('Pasó el tiempo para activar tu autenticador')
    pulsar('Volver a ingresar')
    expect(el.querySelector('h1')?.textContent).toContain('Bienvenido de vuelta')
  })

  it('error: si el correo no salió lo dice y se queda en la credencial', () => {
    credencial('AP-CU04-15')
    expect(el.querySelector('ap-alerta')?.textContent).toContain('No pudimos enviarte el correo')
    expect(el.querySelector('input[type="password"]')).not.toBeNull()
  })

  it('error: si falta esperar para otro código, dice desde cuándo', () => {
    credencial('AP-CU04-15', { desde: '2026-12-28T04:05:20Z' })
    expect(el.querySelector('ap-alerta')?.textContent).toContain('a partir del 28 dic 2026, 00:06 (La Paz)')
    expect(el.querySelector('input[type="password"]')).not.toBeNull()
  })

  it('código de respaldo: valida la forma antes de enviar y viaja con su tipo', () => {
    credencial('AP-CU04-03')
    pulsar('Usar un código de respaldo')
    escribir('ap-segundo-paso ap-campo input', '0000-1111')
    enviar()
    http.expectNone(`${GW}/sesiones`)
    expect(el.textContent).toContain('tiene 24 letras y números')
    escribir('ap-segundo-paso ap-campo input', CODIGOS[0]!)
    enviar()
    expect(http.expectOne(`${GW}/sesiones`).request.body.factor).toEqual({ tipo: 'RESPALDO', valor: CODIGOS[0] })
  })
})
