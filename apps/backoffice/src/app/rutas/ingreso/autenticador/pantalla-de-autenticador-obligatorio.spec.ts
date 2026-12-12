import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { PantallaDeAutenticadorObligatorio } from './pantalla-de-autenticador-obligatorio'

const GW = 'https://gateway.test/api/v1'
const BASE = `${GW}/sesion/factores/totp`
const token = `x.${btoa(JSON.stringify({ permisos: [], rol: 'oficial', sub: 'op-1' })).replace(/=+$/, '')}.f`
// SYNTHETIC seed (RFC 6238 test vector), not a real secret.
const FACTOR = { factorId: 'f1000000-0000-4000-8000-0000000000f1', semilla: 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ', uriOtpauth: 'otpauth://totp/AportaYa:SINT?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=AportaYa' }

/** L2 · the mandatory enrolment after sign-in, against the HTTP double: accepted, boundary and error. */
describe('PantallaDeAutenticadorObligatorio', () => {
  let fixture: ComponentFixture<PantallaDeAutenticadorObligatorio>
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
    fixture = TestBed.createComponent(PantallaDeAutenticadorObligatorio)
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
  const hastaElQr = () => {
    http.expectOne(BASE).flush({ confirmado: false })
    fixture.detectChanges()
    pulsar('Generar mi código QR')
    const pedido = http.expectOne((r) => r.method === 'POST' && r.url === BASE)
    expect(pedido.request.body).toBeNull()
    pedido.flush(FACTOR, { status: 201, statusText: 'Created' })
    fixture.detectChanges()
  }

  beforeEach(() => TestBed.resetTestingModule())

  it('aceptado: sin TOTP muestra el QR, confirma el código y sigue a volverA', () => {
    montar()
    hastaElQr()
    expect(el.querySelector('ap-codigo-qr')).not.toBeNull()
    expect(el.textContent).toContain(FACTOR.semilla)
    escribirCodigo('287082')
    enviar()
    const confirmacion = http.expectOne(`${BASE}/${FACTOR.factorId}/confirmacion`)
    expect(confirmacion.request.body).toEqual({ codigo: '287082' })
    confirmacion.flush({ factorId: FACTOR.factorId, confirmadoEn: '2026-12-12T15:00:00Z' })
    expect(navegar).toHaveBeenCalledWith('/grupos', { replaceUrl: true })
  })

  it('aceptado: si ya estaba confirmado, no muestra nada y sigue', () => {
    montar('/tablero')
    http.expectOne(BASE).flush({ confirmado: true })
    expect(navegar).toHaveBeenCalledWith('/tablero', { replaceUrl: true })
  })

  it('límite: volverA externo o a la misma pantalla se ignora y va al tablero', () => {
    montar('//malicioso.example')
    http.expectOne(BASE).flush({ confirmado: true })
    expect(navegar).toHaveBeenCalledWith('/tablero', { replaceUrl: true })
  })

  it('límite: un código incompleto no sale a la red y se avisa en el campo', () => {
    montar()
    hastaElQr()
    escribirCodigo('123')
    enviar()
    http.expectNone(`${BASE}/${FACTOR.factorId}/confirmacion`)
    expect(el.textContent).toContain('El código tiene 6 dígitos')
  })

  it('error: AP-CU04-04 queda en el campo del código y no navega', () => {
    montar()
    hastaElQr()
    escribirCodigo('000000')
    enviar()
    http.expectOne(`${BASE}/${FACTOR.factorId}/confirmacion`).flush({ codigo: 'AP-CU04-04', mensaje: 'texto del backend' }, { status: 422, statusText: 'Unprocessable Entity' })
    fixture.detectChanges()
    const input = el.querySelector('input[autocomplete="one-time-code"]') as HTMLInputElement
    expect(input.getAttribute('aria-invalid')).toBe('true')
    expect(el.textContent).toContain('no coincide con el QR nuevo')
    expect(el.textContent).not.toContain('texto del backend')
    expect(navegar).not.toHaveBeenCalled()
  })

  it('error: sin respuesta del estado muestra un error accionable con reintento', () => {
    montar()
    http.expectOne(BASE).flush({}, { status: 503, statusText: 'Service Unavailable' })
    fixture.detectChanges()
    expect(el.textContent).toContain('No pudimos revisar tu autenticador.')
    pulsar('Volver a intentar')
    http.expectOne(BASE).flush({ confirmado: true })
    expect(navegar).toHaveBeenCalledWith('/grupos', { replaceUrl: true })
  })
})
