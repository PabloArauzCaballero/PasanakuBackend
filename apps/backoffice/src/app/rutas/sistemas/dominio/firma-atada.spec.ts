import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { of, throwError, type Observable } from 'rxjs'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { AVISOS_DE_FIRMA, FirmaAtada, SIN_PEDIR } from './firma-atada'
import type { AtaduraSinMonto } from './paso-de-seguridad-v2'

/** `FirmaAtada` in two steps **[against simulated identity HTTP, SYNTHETIC data]**: right, edge and invalid levels. */
const GW = 'http://gw/api/v1'
const ATADURA: AtaduraSinMonto = { acto: 'VERIFICAR_CUENTA_DESTINO', recurso: 'c0ffee00-1111-4222-8333-444455556666' }
const EVIDENCIA = 'v2.'.padEnd(40, 'e')
const VENCE = '2999-01-01T00:00:00Z'
const traducir = (e: ErrorTraducido) => (e.codigo === 'AP-CU04-04' ? { mensaje: 'código malo', campo: 'codigo' as const } : { mensaje: 'otro' })

describe('FirmaAtada · step-up en dos pasos', () => {
  let http: HttpTestingController
  let firma: FirmaAtada
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    firma = TestBed.runInInjectionContext(() => new FirmaAtada())
  })
  afterEach(() => http.verify())

  const abrirCon = (tipoDeFactor: string, id = 'd1') => http.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: id, expiraEn: VENCE, tipoDeFactor })
  const firmar = (op = vi.fn<(e: string) => Observable<unknown>>(() => of('ok'))) => {
    const salida = { valor: undefined as unknown, error: undefined as unknown }
    firma.firmar(ATADURA, op).subscribe({ next: (v) => (salida.valor = v), error: (e) => (salida.error = e) })
    return { op, salida }
  }

  it('correcto: con correo pide el código, el campo lo dice y verifica con CORREO contra el desafío que lo envió', () => {
    expect(firma.origen()).toEqual(SIN_PEDIR)
    firma.pedir(ATADURA)
    expect(firma.pidiendo()).toBe(true)
    abrirCon('CORREO')
    expect(firma.origen().etiqueta).toContain('por correo')
    expect(firma.reenviable()).toBe(true)
    firma.escribir('123456')
    const { op, salida } = firmar()
    const v = http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
    expect(v.request.body).toEqual({ factor: { tipo: 'CORREO', valor: '123456' } })
    v.flush({ evidencia: EVIDENCIA, expiraEn: VENCE, jti: 'j' })
    expect(op.mock.calls[0]?.[0]).toBe(EVIDENCIA)
    expect(salida.valor).toBe('ok')
  })

  it('límite: con TOTP no hace falta pedir: abre y verifica al confirmar', () => {
    firma.escribir('654321')
    firmar()
    abrirCon('TOTP')
    http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: VENCE, jti: 'j' })
  })

  it('límite: un código de correo escrito sin pedirlo no se verifica; el nuevo ya va en camino', () => {
    firma.escribir('111111')
    const { op, salida } = firmar()
    abrirCon('CORREO')
    http.expectNone(`${GW}/sesiones/desafios/d1/verificacion`)
    expect(firma.fallo(salida.error, traducir, 'local')).toEqual({ tipo: 'rechazado' })
    expect(op).not.toHaveBeenCalled()
    expect(firma.error()).toBe(AVISOS_DE_FIRMA.codigoNuevo)
    expect(firma.codigo()).toBe('')
    expect(firma.origen().etiqueta).toContain('por correo')
  })

  it('límite: sin respuesta conserva la evidencia y el reintento no abre otro desafío', () => {
    firma.escribir('123456')
    const op = vi.fn<(e: string) => Observable<unknown>>(() => of('ok')).mockReturnValueOnce(throwError(() => ({ estado: 503 }))).mockReturnValue(of('ok'))
    const { salida } = firmar(op)
    abrirCon('TOTP')
    http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: VENCE, jti: 'j' })
    expect(firma.fallo(salida.error, traducir, 'local')).toEqual({ tipo: 'sinConfirmar' })
    expect(firma.conEvidencia()).toBe(true)
    firmar(op)
    http.expectNone(`${GW}/sesiones/desafios`)
    expect(op.mock.calls.at(-1)?.[0]).toBe(EVIDENCIA)
  })

  it('inválido: un código de correo rechazado manda uno nuevo y lo avisa en el campo', () => {
    firma.pedir(ATADURA)
    abrirCon('CORREO')
    firma.escribir('999999')
    const { salida } = firmar()
    http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ codigo: 'AP-CU04-04', mensaje: 'crudo' }, { status: 422, statusText: 'x' })
    expect(firma.fallo(salida.error, traducir, 'local')).toEqual({ tipo: 'rechazado' })
    expect(firma.error()).toBe('código malo')
    abrirCon('CORREO', 'd2')
    expect(firma.error()).toBe(AVISOS_DE_FIRMA.reenviado)
    expect(firma.codigo()).toBe('')
  })

  it('inválido: si no se puede pedir el código lo dice en el campo; limpiar vuelve al texto neutro', () => {
    firma.pedir(ATADURA)
    http.expectOne(`${GW}/sesiones/desafios`).flush(null, { status: 503, statusText: 'x' })
    expect(firma.error()).toBe(AVISOS_DE_FIRMA.noSePidio)
    expect(firma.pidiendo()).toBe(false)
    firma.limpiar()
    expect(firma.origen()).toEqual(SIN_PEDIR)
    expect(firma.error()).toBe('')
  })

  it('inválido: una atadura fuera de contrato no toca la red', () => {
    firma.escribir('123456')
    let error: unknown
    firma.firmar({ acto: 'VERIFICAR_CUENTA_DESTINO', recurso: 'no-uuid' }, () => of(1)).subscribe({ error: (e) => (error = e) })
    expect(firma.fallo(error, traducir, 'local')).toEqual({ tipo: 'rechazado', aviso: 'local' })
    http.expectNone(`${GW}/sesiones/desafios`)
  })
})
