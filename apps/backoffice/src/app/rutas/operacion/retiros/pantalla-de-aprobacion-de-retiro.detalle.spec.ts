import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting, type TestRequest } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import type { RetiroEnRevision } from './dominio/cu11-retiros-en-revision'
import { PantallaDeAprobacionDeRetiro } from './pantalla-de-aprobacion-de-retiro'
import { CODIGO, EVIDENCIA, firmarRetiro } from './retiro.pruebas'

/**
 * UX-P-01 · **UI contra HTTP simulado** (datos SINTÉTICOS): la orden que se decide sale del servidor (bandeja
 * `listarRetirosEnRevision`), nunca del estado de navegación, y la decisión se confirma con el monto neto antes de enviarse.
 */
const GW = 'http://gw/api/v1'
const U = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const ORDEN = U(1)
const d = (monto: string) => ({ monto, moneda: 'BOB' })
const fila = (id: string): RetiroEnRevision => ({ ordenRetiroId: id, cuentaBilleteraId: U(50), solicitadaPor: U(60), solicitado: d('1500.00'), costo: d('3.50'), neto: d('1496.50'), mfaVerificado: true, solicitadaEn: '2026-12-01T14:00:00Z', ventanaEnfriamientoHasta: null, puedeDecidir: true }) as RetiroEnRevision
const esLista = (r: { method: string; url: string }) => r.method === 'GET' && r.url.endsWith('/billetera/retiros')
const APROBAR = `${GW}/billetera/retiros/${ORDEN}/aprobacion`
const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? ''

describe('PantallaDeAprobacionDeRetiro · UX-P-01 · detalle del servidor y confirmación [UI contra HTTP simulado]', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['RETIRO_APROBAR'], 'TESORERIA', 'tes-1')
  })

  async function abrir(): Promise<ComponentFixture<PantallaDeAprobacionDeRetiro>> {
    const f = TestBed.createComponent(PantallaDeAprobacionDeRetiro)
    f.componentRef.setInput('ordenId', ORDEN)
    f.detectChanges()
    return f
  }
  async function responder(f: ComponentFixture<unknown>, r: TestRequest, cuerpo: object, status = 200) {
    r.flush(cuerpo, { status, statusText: 'x' })
    // La búsqueda es una promesa (firstValueFrom), no una tarea que Angular rastree: se deja correr su cadena y recién se mira.
    await new Promise((listo) => setTimeout(listo, 0))
    await f.whenStable()
    f.detectChanges()
  }

  it('correcto: por enlace directo trae la orden del servidor (montos, segundo factor, quién pidió) y confirma con el neto antes de enviar', async () => {
    const f = await abrir()
    expect(texto(f)).toContain('Buscando la orden')
    await responder(f, http.expectOne(esLista), { items: [fila(U(9)), fila(ORDEN)], proximoFecha: null, proximoId: null })
    expect(texto(f)).toContain('Bs 1.496,50')
    expect(texto(f)).toContain('Con segundo factor')
    expect(texto(f)).toContain(U(60))
    expect(texto(f)).toContain('no publica la cuenta bancaria de destino')
    f.componentInstance['desenlace'].set('AUTORIZADA')
    f.componentInstance['firma'].codigo.set(CODIGO)
    await f.componentInstance['revisar']()
    f.detectChanges()
    http.expectNone(APROBAR)
    http.expectNone(`${GW}/sesiones/desafios`)
    expect(f.componentInstance['confirmando']()).toBe(true)
    expect(f.componentInstance['textoDeConfirmacion']()).toContain('Bs 1.496,50')
    f.componentInstance['enviar']()
    // B-59: la firma va atada a la orden y a lo SOLICITADO (1500.00), no al neto que se mostró.
    firmarRetiro(http, GW, 'APROBAR_RETIRO', ORDEN, '1500.00')
    const aprobar = http.expectOne(APROBAR)
    expect(aprobar.request.body).toEqual({ desenlace: 'AUTORIZADA', evidenciaMfa: EVIDENCIA })
    await responder(f, aprobar, { ordenRetiroId: ORDEN, estado: 'AUTORIZADA', aprobadaPor: 'tes-1' })
    expect(f.componentInstance['confirmando']()).toBe(false)
  })

  it('límite: la orden está en la segunda página de la bandeja: la sigue por cursor hasta encontrarla', async () => {
    const f = await abrir()
    await responder(f, http.expectOne(esLista), { items: [fila(U(9))], proximoFecha: '2026-12-01T13:00:00Z', proximoId: U(9) })
    const segunda = http.expectOne(esLista)
    expect(segunda.request.params.get('despuesDeId')).toBe(U(9))
    await responder(f, segunda, { items: [fila(ORDEN)], proximoFecha: null, proximoId: null })
    expect(f.componentInstance['busqueda']()).toBe('hallada')
  })

  it('inválido: si la orden no está en revisión no hay confirmación ni envío; si la bandeja falla, lo dice y no decide a ciegas', async () => {
    const f = await abrir()
    await responder(f, http.expectOne(esLista), { items: [fila(U(9))], proximoFecha: null, proximoId: null })
    expect(texto(f)).toContain('no está esperando una segunda firma')
    f.componentInstance['desenlace'].set('AUTORIZADA')
    f.componentInstance['firma'].codigo.set(CODIGO)
    // Revisar vuelve a preguntar al servidor (pudo entrar en revisión después); sigue sin estar → no hay confirmación.
    const otraVez = f.componentInstance['revisar']()
    await responder(f, http.expectOne(esLista), { items: [], proximoFecha: null, proximoId: null })
    await otraVez
    expect(f.componentInstance['confirmando']()).toBe(false)
    http.expectNone(APROBAR)

    f.componentInstance['ordenEscrita'].set(U(2))
    const busqueda = f.componentInstance['revisar']()
    await responder(f, http.expectOne(esLista), { codigo: 'AP-CU11-14', mensaje: 'x', trazaId: 't' }, 500)
    await busqueda
    f.detectChanges()
    expect(f.componentInstance['busqueda']()).toBe('error')
    expect(texto(f)).toContain('No pudimos traer la orden')
    expect(f.componentInstance['confirmando']()).toBe(false)
    http.expectNone(`${GW}/billetera/retiros/${U(2)}/aprobacion`)
  })

  /** Responde `n` páginas llenas que NO traen la orden, cada una con cursor a la siguiente. */
  async function paginasSinLaOrden(f: ComponentFixture<unknown>, n: number) {
    for (let i = 0; i < n; i++) await responder(f, http.expectOne(esLista), { items: [fila(U(100 + i))], proximoFecha: '2026-12-01T13:00:00Z', proximoId: U(100 + i) })
  }

  it('límite (tope de búsqueda): la orden en la página 10, la última que se recorre, se encuentra', async () => {
    const f = await abrir()
    await paginasSinLaOrden(f, 9)
    await responder(f, http.expectOne(esLista), { items: [fila(ORDEN)], proximoFecha: '2026-12-01T12:00:00Z', proximoId: ORDEN })
    expect(f.componentInstance['busqueda']()).toBe('hallada')
    http.expectNone(esLista)
  })

  it('límite (más allá del tope): con páginas por delante NO afirma que no exista: «no se pudo ubicar», sin confirmación ni envío', async () => {
    const f = await abrir()
    await paginasSinLaOrden(f, 10)
    http.expectNone(esLista)
    expect(f.componentInstance['busqueda']()).toBe('sinUbicar')
    expect(texto(f)).toContain('No pudimos ubicar esta orden')
    expect(texto(f)).not.toContain('no está esperando una segunda firma')
    f.componentInstance['desenlace'].set('AUTORIZADA')
    f.componentInstance['firma'].codigo.set(CODIGO)
    const revision = f.componentInstance['revisar']()
    await paginasSinLaOrden(f, 10)
    await revision
    expect(f.componentInstance['confirmando']()).toBe(false)
    http.expectNone(APROBAR)
  })

  it('R4-16: si la orden la pidió quien mira (puedeDecidir=false) no se ofrece decidir: botón deshabilitado y el motivo a la vista', async () => {
    const f = await abrir()
    await responder(f, http.expectOne(esLista), { items: [{ ...fila(ORDEN), puedeDecidir: false }], proximoFecha: null, proximoId: null })
    const boton = [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('ap-boton button')].find((b) => b.textContent?.includes('Registrar mi decisión'))!
    expect(boton.disabled).toBe(true)
    expect(texto(f)).toContain('La pediste vos: la decide otra persona.')
  })
})
