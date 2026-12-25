import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import type { SolicitudDeRecuperacion } from '../dominio/cuenta'
import { DecisionDeRecuperacion, TEXTOS_DE_FIRMA as F } from './decision-de-recuperacion'

/** Approving a recovery with step-up in two steps **[against simulated identity HTTP, SYNTHETIC data]**: three levels. */
const GW = 'http://gw/api/v1'
const ID = '5e1f0000-aaaa-4bbb-8ccc-000000000001'
const SOLICITUD = { id: ID, usuarioId: 'u-1', nombres: 'Ana', apellidos: 'Prueba', alcance: 'CLAVE', estado: 'PENDIENTE', solicitadaEn: '2026-12-12T10:00:00Z', motivo: 'Perdí el teléfono' } as SolicitudDeRecuperacion
const EVIDENCIA = 'v2.'.padEnd(40, 'r')
const VENCE = '2999-01-01T00:00:00Z'
const MOTIVO = 'Identidad confirmada por videollamada'
const APROBAR = `${GW}/cuenta/recuperaciones/${ID}/aprobacion`

describe('DecisionDeRecuperacion · step-up APROBAR_RECUPERACION', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => http.verify())

  function crear(decision: 'aprobacion' | 'rechazo') {
    const f = TestBed.createComponent(DecisionDeRecuperacion<SolicitudDeRecuperacion>)
    const emitidas: SolicitudDeRecuperacion[] = []
    f.componentInstance.decidida.subscribe((s) => emitidas.push(s))
    f.componentRef.setInput('solicitud', SOLICITUD)
    f.componentRef.setInput('decision', decision)
    f.detectChanges()
    return { f, el: f.nativeElement as HTMLElement, emitidas }
  }
  const abrirDesafio = (tipoDeFactor: string, id = 'd1') => {
    const d = http.expectOne(`${GW}/sesiones/desafios`)
    expect(d.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto: 'APROBAR_RECUPERACION', recurso: ID })
    d.flush({ desafioId: id, expiraEn: VENCE, tipoDeFactor })
  }
  const escribir = (f: ComponentFixture<unknown>, selector: string, valor: string) => {
    const i = (f.nativeElement as HTMLElement).querySelector(selector) as HTMLInputElement
    i.value = valor
    i.dispatchEvent(new Event('input'))
    f.detectChanges()
  }
  const confirmar = (f: ComponentFixture<unknown>, texto: string) => {
    Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)!.click()
    f.detectChanges()
  }
  const verificar = (tipo: string, valor = '481516') => {
    const v = http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
    expect(v.request.body).toEqual({ factor: { tipo, valor } })
    v.flush({ evidencia: EVIDENCIA, expiraEn: VENCE, jti: 'j' })
  }

  it('correcto con correo (D39): al abrir pide el código, el campo lo dice y aprueba con la evidencia atada', () => {
    const { f, el, emitidas } = crear('aprobacion')
    abrirDesafio('CORREO')
    f.detectChanges()
    expect(el.querySelector('[data-testid=origen-del-codigo]')?.textContent).toContain('Te enviamos un código a tu correo')
    expect(el.querySelector('ap-campo-otp label')?.textContent).toContain('te enviamos por correo')
    escribir(f, 'textarea', MOTIVO)
    escribir(f, 'ap-campo-otp input', '481516')
    confirmar(f, 'Aprobar recuperación')
    verificar('CORREO')
    const req = http.expectOne(APROBAR)
    expect(req.request.body).toEqual({ motivo: MOTIVO, evidenciaMfa: EVIDENCIA })
    req.flush({ ...SOLICITUD, estado: 'APROBADA' })
    expect(emitidas).toHaveLength(1)
  })

  it('límite: rechazar no firma nada y manda solo el motivo', () => {
    const { f, el } = crear('rechazo')
    http.expectNone(`${GW}/sesiones/desafios`)
    expect(el.querySelector('ap-campo-otp')).toBeNull()
    escribir(f, 'textarea', MOTIVO)
    confirmar(f, 'Rechazar recuperación')
    const req = http.expectOne(`${GW}/cuenta/recuperaciones/${ID}/rechazo`)
    expect(req.request.body).toEqual({ motivo: MOTIVO })
    req.flush({ ...SOLICITUD, estado: 'RECHAZADA' })
  })

  it('límite: sin respuesta conserva motivo y evidencia; el reintento no pide otro código', () => {
    const { f, el } = crear('aprobacion')
    abrirDesafio('TOTP')
    escribir(f, 'textarea', MOTIVO)
    escribir(f, 'ap-campo-otp input', '481516')
    confirmar(f, 'Aprobar recuperación')
    verificar('TOTP')
    http.expectOne(APROBAR).flush(null, { status: 503, statusText: 'x' })
    f.detectChanges()
    expect(el.textContent).toContain(F.sinConfirmar)
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toBe(MOTIVO)
    confirmar(f, 'Aprobar recuperación')
    http.expectNone(`${GW}/sesiones/desafios`)
    const r2 = http.expectOne(APROBAR)
    expect(r2.request.body.evidenciaMfa).toBe(EVIDENCIA)
    r2.flush(SOLICITUD)
  })

  it('inválido: sin código no toca la red y lo dice en el campo', () => {
    const { f, el } = crear('aprobacion')
    abrirDesafio('CORREO')
    escribir(f, 'textarea', MOTIVO)
    confirmar(f, 'Aprobar recuperación')
    expect(el.textContent).toContain(F.codigoFalta)
    http.expectNone(`${GW}/sesiones/desafios/d1/verificacion`)
  })

  it('inválido: 422 AP-CU08-09 va al campo del código, sin texto crudo, y con correo manda un código nuevo', () => {
    const { f, el } = crear('aprobacion')
    abrirDesafio('CORREO')
    escribir(f, 'textarea', MOTIVO)
    escribir(f, 'ap-campo-otp input', '481516')
    confirmar(f, 'Aprobar recuperación')
    verificar('CORREO')
    http.expectOne(APROBAR).flush({ codigo: 'AP-CU08-09', mensaje: 'texto crudo' }, { status: 422, statusText: 'x' })
    f.detectChanges()
    expect(el.textContent).toContain('Falta confirmar con tu segundo factor')
    expect(el.textContent).not.toContain('texto crudo')
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toBe(MOTIVO)
    abrirDesafio('CORREO', 'd2')
    f.detectChanges()
    expect(el.textContent).toContain('Te enviamos uno nuevo')
  })
})
