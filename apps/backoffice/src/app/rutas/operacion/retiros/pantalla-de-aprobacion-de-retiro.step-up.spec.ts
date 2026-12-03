import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { ejemploDe } from '@aportaya/simulado'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { PantallaDeAprobacionDeRetiro } from './pantalla-de-aprobacion-de-retiro'
import { CODIGO, EVIDENCIA, firmarRetiro, ordenEnRevision } from './retiro.pruebas'

/**
 * B-59 · la firma del retiro con step-up v2, **contra doble** de identidad 1.2.0 y nucleo-financiero 1.8.0 (EJEC-13 y
 * EJEC-10, no integrados en esta rama; regla 65): tres niveles —correcto (en el spec principal), límite (desafío
 * vencido) e inválido (sin código, sin orden del servidor, evidencia rechazada, sesión que no es de operador)—.
 */
const ORDEN = '2e4c38bf-2985-4b9d-87c9-332257d1445c'
const GW = 'http://gw/api/v1'
const URL = `${GW}/billetera/retiros/${ORDEN}/aprobacion`
const OK = ejemploDe('nucleo-financiero', 'aprobarRetiro', 'ok').cuerpo as { ordenRetiroId: string; estado: string; aprobadaPor: string }

describe('PantallaDeAprobacionDeRetiro · B-59 · step-up v2 [UI contra doble de identidad 1.2.0 y nucleo 1.8.0]', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['RETIRO_APROBAR'], 'TESORERIA', 'tes-1')
  })

  function montar(): ComponentFixture<PantallaDeAprobacionDeRetiro> {
    const f = TestBed.createComponent(PantallaDeAprobacionDeRetiro)
    f.detectChanges()
    return f
  }
  const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? ''
  const cargar = (f: ComponentFixture<PantallaDeAprobacionDeRetiro>, orden: string, desenlace: string, motivo = '', codigo = CODIGO) => {
    f.componentInstance['resumen'].set(ordenEnRevision(orden))
    f.componentInstance['firma'].codigo.set(codigo)
    f.componentInstance['ordenEscrita'].set(orden)
    f.componentInstance['desenlace'].set(desenlace)
    f.componentInstance['motivo'].set(motivo)
    f.detectChanges()
  }
  const sinRespuesta = (p: { error: (e: ProgressEvent, o: { status: number }) => void }) => p.error(new ProgressEvent('error'), { status: 0 })
  const firmar = (acto: 'APROBAR_RETIRO' | 'RECHAZAR_RETIRO' = 'APROBAR_RETIRO') => firmarRetiro(http, GW, acto, ORDEN)

  it('respuesta perdida: queda «sin confirmar», conserva lo escrito y el reintento sale con LA MISMA clave de idempotencia', () => {
    const f = montar()
    cargar(f, ORDEN, 'AUTORIZADA', 'Todo en orden')
    f.componentInstance['enviar']()
    firmar()
    const primera = http.expectOne(URL)
    const clave = primera.request.headers.get('Idempotency-Key')
    sinRespuesta(primera)
    f.detectChanges()
    expect(texto(f)).toContain('No pudimos confirmar si tu decisión quedó registrada')
    expect(f.componentInstance['motivo']()).toBe('Todo en orden')
    expect(f.componentInstance['ordenEscrita']()).toBe(ORDEN)
    f.componentInstance['enviar']()
    // La evidencia del intento sin respuesta se reusa: no se abre otro desafío y el cuerpo (y la clave) son los mismos.
    http.expectNone(`${GW}/sesiones/desafios`)
    const segunda = http.expectOne(URL)
    expect(segunda.request.headers.get('Idempotency-Key')).toBe(clave)
    expect(segunda.request.body).toEqual({ desenlace: 'AUTORIZADA', motivo: 'Todo en orden', evidenciaMfa: EVIDENCIA })
    segunda.flush(OK)
    f.detectChanges()
    expect(texto(f)).toContain('quedó autorizada')
  })

  it('B1 de REV-15: con evidencia pendiente (respuesta perdida) orden, desenlace y motivo quedan bloqueados; un rechazo los libera', () => {
    const f = montar()
    const controles = () => [...(f.nativeElement as HTMLElement).querySelectorAll('input, textarea')]
    cargar(f, ORDEN, 'AUTORIZADA', 'Todo en orden')
    expect(controles().some((c) => !c.matches(':disabled'))).toBe(true)
    f.componentInstance['enviar']()
    firmar()
    sinRespuesta(http.expectOne(URL))
    f.detectChanges()
    expect(controles().length).toBeGreaterThan(0)
    expect(controles().every((c) => c.matches(':disabled'))).toBe(true)
    f.componentInstance['enviar']()
    http.expectOne(URL).flush({ codigo: 'AP-CU11-07', mensaje: 'x' }, { status: 422, statusText: 'x' })
    f.detectChanges()
    expect(controles().some((c) => !c.matches(':disabled'))).toBe(true)
  })

  it('sin código: error junto al campo del código y ninguna petición (ni desafío ni aprobación)', () => {
    const f = montar()
    cargar(f, ORDEN, 'AUTORIZADA', '', '12')
    f.componentInstance['enviar']()
    f.detectChanges()
    expect(texto(f)).toContain('Escribí el código de 6 dígitos')
    expect((f.nativeElement as HTMLElement).querySelector('ap-campo-otp input')!.getAttribute('aria-invalid')).toBe('true')
    http.expectNone(`${GW}/sesiones/desafios`)
    http.expectNone(URL)
  })

  it('sin la orden leída del servidor no se firma: no hay monto que atar', () => {
    const f = montar()
    cargar(f, ORDEN, 'AUTORIZADA')
    f.componentInstance['resumen'].set(null)
    f.componentInstance['enviar']()
    http.expectNone(`${GW}/sesiones/desafios`)
  })

  it('inválido (AP-CU11-07, evidencia de otra orden/monto o vencida): el error va al código, se borra el código y lo demás se conserva; el reintento abre otro desafío', () => {
    const f = montar()
    cargar(f, ORDEN, 'RECHAZADA', 'Titular no coincide')
    f.componentInstance['enviar']()
    firmar('RECHAZAR_RETIRO')
    http.expectOne(URL).flush({ codigo: 'AP-CU11-07', mensaje: 'crudo', trazaId: 't' }, { status: 422, statusText: 'x' })
    f.detectChanges()
    expect(texto(f)).toContain('El código no sirve para esta decisión')
    expect(texto(f)).not.toContain('crudo')
    expect(f.componentInstance['firma'].codigo()).toBe('')
    expect(f.componentInstance['motivo']()).toBe('Titular no coincide')
    expect(f.componentInstance['desenlace']()).toBe('RECHAZADA')
    f.componentInstance['firma'].codigo.set(CODIGO)
    f.componentInstance['enviar']()
    firmar('RECHAZAR_RETIRO')
    http.expectOne(URL).flush({ ...OK, estado: 'RECHAZADA' })
    f.detectChanges()
    expect(texto(f)).toContain('la orden quedó rechazada')
  })

  it('límite (desafío vencido en la verificación, AP-CU04-08): al campo del código, sin aprobación', () => {
    const f = montar()
    cargar(f, ORDEN, 'AUTORIZADA')
    f.componentInstance['enviar']()
    http.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd1', expiraEn: 'x' })
    http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ codigo: 'AP-CU04-08' }, { status: 422, statusText: 'x' })
    f.detectChanges()
    expect(texto(f)).toContain('El código ya se usó o venció')
    http.expectNone(URL)
  })

  it('inválido (403 AP-CU11-17, sesión que no es de operador): mensaje accionable arriba, nunca el crudo', () => {
    const f = montar()
    cargar(f, ORDEN, 'AUTORIZADA')
    f.componentInstance['enviar']()
    firmar()
    http.expectOne(URL).flush({ codigo: 'AP-CU11-17', mensaje: 'crudo', trazaId: 't' }, { status: 403, statusText: 'x' })
    f.detectChanges()
    expect(texto(f)).toContain('solo la puede firmar una sesión de operador')
    expect(texto(f)).not.toContain('crudo')
  })
})

