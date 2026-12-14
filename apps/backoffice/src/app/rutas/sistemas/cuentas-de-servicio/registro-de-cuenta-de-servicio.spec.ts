import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import type { CandidataACuentaDeServicio } from '../dominio/gobierno-de-roles'
import { GW_DE_PRUEBA as GW } from '../compartido/pruebas-http.apoyo'
import { estabilizar, pulsar, texto } from '../compartido/pruebas.apoyo'
import { EVIDENCIA_DE_PRUEBA, atenderDesafioAlAbrir, escribirCodigoDePrueba, verificarPasoDeSeguridad } from '../usuarios-internos/paso-de-seguridad.pruebas'
import { RegistroDeCuentaDeServicio } from './registro-de-cuenta-de-servicio'

const ENTREGAS: CandidataACuentaDeServicio = { usuarioId: '11111111-1111-4111-8111-111111111111', codigoPublico: 'SVCENTREGAS', rolCodigo: 'SERVICIO_ENTREGAS' }
const GRUPOS: CandidataACuentaDeServicio = { usuarioId: '22222222-2222-4222-8222-222222222222', codigoPublico: 'SVCGRUPOS', rolCodigo: 'SERVICIO_GRUPOS' }
const CANDIDATAS = [ENTREGAS, GRUPOS]
const URL_CANDIDATAS = `${GW}/cuentas-servicio/candidatas`

function escribir(raiz: Element, etiqueta: string, valor: string): void {
  const label = Array.from(raiz.querySelectorAll('label')).find((l) => texto(l).startsWith(etiqueta))!
  const control = raiz.ownerDocument.getElementById(label.htmlFor) as HTMLInputElement | HTMLTextAreaElement
  control.value = valor
  control.dispatchEvent(new Event('input'))
}
const selector = (el: Element) => el.querySelector('ap-lista-de-opciones select') as HTMLSelectElement | null
const registrar = (el: Element) => Array.from(el.querySelectorAll('button')).find((b) => texto(b) === 'Registrar') as HTMLButtonElement
const errorBajo = (el: Element, host: string) => texto(Array.from(el.querySelectorAll(host)).find((h) => h.querySelector('[role=alert]'))?.querySelector('[role=alert]'))

describe('RegistroDeCuentaDeServicio · selector de candidatas (doble del gateway, regla 65)', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => { atenderDesafioAlAbrir(http, GW); http.verify() })

  async function montar(candidatas: CandidataACuentaDeServicio[] = CANDIDATAS) {
    const f = TestBed.createComponent(RegistroDeCuentaDeServicio)
    f.detectChanges()
    http.expectOne(URL_CANDIDATAS).flush(candidatas)
    return { f, el: await estabilizar(f) }
  }
  /** Runs change detection until the candidate list is requested again (`match` consumes what it finds: keep it). */
  function pedidoDeCandidatas(f: ComponentFixture<unknown>) {
    let pedidos = http.match(URL_CANDIDATAS)
    for (let i = 0; i < 3 && pedidos.length === 0; i++) {
      f.detectChanges()
      pedidos = http.match(URL_CANDIDATAS)
    }
    return pedidos
  }
  function responderCandidatas(f: ComponentFixture<unknown>, cuerpo: CandidataACuentaDeServicio[]) {
    const pedidos = pedidoDeCandidatas(f)
    expect(pedidos).toHaveLength(1)
    pedidos[0]?.flush(cuerpo)
  }
  async function completar(f: ComponentFixture<unknown>, el: HTMLElement) {
    const s = selector(el)!
    s.value = GRUPOS.usuarioId
    s.dispatchEvent(new Event('change'))
    escribir(el, 'Nombre', 'Servicio de grupos')
    escribir(el, 'Vence el', '2027-02-01')
    escribir(el, 'Motivo', 'Alta de la cuenta de grupos')
    escribirCodigoDePrueba(el)
    await estabilizar(f)
  }
  async function rechazarCon(codigo: string) {
    const { f, el } = await montar()
    await completar(f, el)
    pulsar(el, 'Registrar')
    verificarPasoDeSeguridad(http, GW, { acto: 'REGISTRAR_CUENTA_DE_SERVICIO' })
    http.expectOne(`${GW}/cuentas-servicio`).flush({ codigo, mensaje: 'org.postgresql.PSQLException' }, { status: 422, statusText: 'Unprocessable' })
    f.detectChanges()
    return { f, el: f.nativeElement as HTMLElement }
  }

  it('cargando: el selector está deshabilitado y lo dice, sin campo de texto para el UUID', async () => {
    const f = TestBed.createComponent(RegistroDeCuentaDeServicio)
    f.detectChanges() // not whenStable: the pending request keeps the app unstable, which is the state under test
    const el = f.nativeElement as HTMLElement
    expect(selector(el)?.disabled).toBe(true)
    expect(texto(el)).toContain('Cargando cuentas aprovisionadas')
    expect(texto(el)).not.toContain('Identificador de la cuenta')
    http.expectOne(URL_CANDIDATAS).flush(CANDIDATAS)
  })

  it('con datos: ofrece cada candidata por código y rol, y el POST lleva el usuarioId elegido', async () => {
    const { f, el } = await montar()
    expect(Array.from(selector(el)!.options).map((o) => texto(o))).toEqual(['Elegí una cuenta aprovisionada', 'SVCENTREGAS · SERVICIO_ENTREGAS', 'SVCGRUPOS · SERVICIO_GRUPOS'])
    expect(registrar(el).disabled).toBe(true)
    await completar(f, el)
    expect(registrar(el).disabled).toBe(false)
    let registrada = false
    f.componentInstance.registrada.subscribe(() => (registrada = true))
    pulsar(el, 'Registrar')
    verificarPasoDeSeguridad(http, GW, { acto: 'REGISTRAR_CUENTA_DE_SERVICIO' })
    const req = http.expectOne(`${GW}/cuentas-servicio`)
    expect(req.request.method).toBe('POST')
    expect(req.request.body).toEqual({ usuarioId: GRUPOS.usuarioId, nombre: 'Servicio de grupos', venceEn: '2027-02-01T23:59:59Z', motivo: 'Alta de la cuenta de grupos', evidenciaMfa: EVIDENCIA_DE_PRUEBA })
    req.flush({ cuentaId: 'c-9', usuarioId: GRUPOS.usuarioId, rolCodigo: 'SERVICIO_GRUPOS', venceEn: '2027-02-01T23:59:59Z' })
    expect(registrada).toBe(true)
  })

  it('vacío: explica por qué no hay cuentas y cómo aprovisionarlas; no deja registrar', async () => {
    const { f, el } = await montar([])
    expect(selector(el)).toBeNull()
    expect(texto(el)).toContain('No hay cuentas para registrar')
    expect(texto(el)).toContain('rol SERVICIO_*')
    expect(registrar(el).disabled).toBe(true)
    pulsar(el, 'Actualizar lista')
    responderCandidatas(f, CANDIDATAS)
    await estabilizar(f)
    expect(selector(el)).not.toBeNull()
  })

  it('error: no muestra el texto crudo y ofrece volver a intentar, conservando lo escrito', async () => {
    const f = TestBed.createComponent(RegistroDeCuentaDeServicio)
    f.detectChanges()
    http.expectOne(URL_CANDIDATAS).flush({ mensaje: 'java.lang.NullPointerException' }, { status: 500, statusText: 'x' })
    const el = await estabilizar(f)
    escribir(el, 'Nombre', 'Servicio de grupos')
    expect(texto(el)).toContain('No pudimos traer las cuentas aprovisionadas')
    expect(texto(el)).not.toContain('NullPointerException')
    pulsar(el, 'Volver a intentar')
    responderCandidatas(f, CANDIDATAS)
    await estabilizar(f)
    expect(selector(el)).not.toBeNull()
    expect((Array.from(el.querySelectorAll('ap-campo input')) as HTMLInputElement[]).map((i) => i.value)).toContain('Servicio de grupos')
  })

  it('AP-CU136-06 (ya registrada): el error va bajo «Cuenta a registrar», no bajo «Nombre», y la lista se refresca', async () => {
    const { f, el } = await rechazarCon('AP-CU136-06')
    expect(errorBajo(el, 'ap-lista-de-opciones')).toContain('Esa cuenta ya está registrada')
    expect(errorBajo(el, 'ap-campo')).toBe('')
    expect(texto(el)).not.toContain('PSQLException')
    responderCandidatas(f, [ENTREGAS])
    await estabilizar(f)
    expect(Array.from(selector(el)!.options).map((o) => texto(o))).not.toContain('SVCGRUPOS · SERVICIO_GRUPOS')
  })

  it('AP-CU136-01 (nombre inválido): el error va bajo «Nombre» y no bajo el selector', async () => {
    const { f, el } = await rechazarCon('AP-CU136-01')
    await estabilizar(f)
    expect(errorBajo(el, 'ap-campo')).toContain('El nombre es obligatorio')
    expect(errorBajo(el, 'ap-lista-de-opciones')).toBe('')
  })
})
