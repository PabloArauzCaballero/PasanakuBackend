import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../nucleo/errores.interceptor'
import { GATEWAY } from '../../nucleo/gateway'
import { PantallaDeAutenticador } from './pantalla-de-autenticador'

const GW = 'https://gateway.test/api/v1'
const BASE = `${GW}/sesion/factores/totp`
// SYNTHETIC seed (RFC 6238 test vector), not a real secret.
const NUEVO = { factorId: 'f1000000-0000-4000-8000-0000000000f2', semilla: 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ', uriOtpauth: 'otpauth://totp/AportaYa:SINT?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&issuer=AportaYa' }
const ERROR_422 = { status: 422, statusText: 'Unprocessable Entity' }

/** L2 · «Mi perfil → Autenticador»: rotation with the current code, then the new QR and its first code. */
describe('PantallaDeAutenticador (Mi perfil)', () => {
  let fixture: ComponentFixture<PantallaDeAutenticador>
  let http: HttpTestingController
  let el: HTMLElement

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: GW },
      ],
    })
    http = TestBed.inject(HttpTestingController)
    fixture = TestBed.createComponent(PantallaDeAutenticador)
    fixture.detectChanges()
    el = fixture.nativeElement as HTMLElement
  })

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
  const activo = () => {
    http.expectOne(BASE).flush({ confirmado: true })
    fixture.detectChanges()
  }
  const rotar = (codigo: string) => {
    escribirCodigo(codigo)
    enviar()
    return http.expectOne(`${BASE}/rotacion`)
  }

  it('aceptado: código actual → QR nuevo → código nuevo → autenticador cambiado', () => {
    activo()
    expect(el.textContent).toContain('Tu autenticador está activo')
    const pedido = rotar('287082')
    expect(pedido.request.body).toEqual({ codigoActual: '287082' })
    pedido.flush(NUEVO, { status: 201, statusText: 'Created' })
    fixture.detectChanges()
    expect(el.querySelector('ap-codigo-qr')).not.toBeNull()
    expect(el.textContent).toContain('sigue funcionando hasta que confirmes el nuevo')
    escribirCodigo('112233')
    enviar()
    const confirmacion = http.expectOne(`${BASE}/${NUEVO.factorId}/confirmacion`)
    expect(confirmacion.request.body).toEqual({ codigo: '112233' })
    confirmacion.flush({ factorId: NUEVO.factorId, confirmadoEn: '2026-12-12T15:00:00Z' })
    fixture.detectChanges()
    expect(el.textContent).toContain('Autenticador cambiado')
    expect(el.querySelector('ap-codigo-qr')).toBeNull()
  })

  it('límite: cancelar con el QR nuevo a la vista vuelve al paso del código actual sin tocar nada', () => {
    activo()
    rotar('287082').flush(NUEVO, { status: 201, statusText: 'Created' })
    fixture.detectChanges()
    const cancelar = Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.includes('Cancelar y seguir con el actual'))!
    cancelar.click()
    fixture.detectChanges()
    expect(el.querySelector('ap-codigo-qr')).toBeNull()
    expect(el.textContent).toContain('Tu autenticador está activo')
    http.verify()
  })

  it('límite: sin el teléfono no se cambia acá; deriva al pedido que aprueba otra persona', () => {
    activo()
    expect(el.querySelector('a[href="/acceso/recuperar"]')?.textContent).toContain('Pedí el cambio')
    expect(el.textContent).not.toContain('Usar un código de respaldo')
  })

  it('error: un código actual que no coincide queda en su campo', () => {
    activo()
    rotar('000000').flush({ codigo: 'AP-CU04-04', mensaje: 'texto del backend' }, ERROR_422)
    fixture.detectChanges()
    const input = el.querySelector('input[autocomplete="one-time-code"]') as HTMLInputElement
    expect(input.getAttribute('aria-invalid')).toBe('true')
    expect(el.textContent).toContain('autenticador actual')
    expect(el.textContent).not.toContain('texto del backend')
  })

  it('error: en el enfriamiento de ADR-038 §5 (AP-CU04-11) explica el plazo sin culpar al código', () => {
    activo()
    rotar('287082').flush({ codigo: 'AP-CU04-11' }, ERROR_422)
    fixture.detectChanges()
    expect(el.textContent).toContain('plazo de espera')
    const input = el.querySelector('input[autocomplete="one-time-code"]') as HTMLInputElement
    expect(input.getAttribute('aria-invalid')).toBeNull()
  })

  it('error: sin respuesta muestra el estado de error con reintento', () => {
    http.expectOne(BASE).flush({}, { status: 503, statusText: 'Service Unavailable' })
    fixture.detectChanges()
    expect(el.textContent).toContain('No pudimos revisar tu autenticador.')
  })
})
