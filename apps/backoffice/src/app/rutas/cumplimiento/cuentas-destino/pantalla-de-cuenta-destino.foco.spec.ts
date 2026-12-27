import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { boton, CODIGO, FILA, firmarCuenta, GW, llenar, mirar, MOTIVO, URL, vista } from './cuenta-destino.pruebas'
import { PantallaDeCuentaDestino } from './pantalla-de-cuenta-destino'
import { textosCuentaDestino as T } from './textos'

const EN_REVISION = { ...vista, estado: 'EN_REVISION', entidadFinanciera: 'Otro banco', moneda: 'USD' }

/** P-25 · dónde queda el foco, el error de la cuenta y qué cambió desde el rechazo **[UI contra HTTP simulado]**. */
describe('PantallaDeCuentaDestino · foco, error de la cuenta y rechazo que se revisa', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['VERIFICACION_RESOLVER'], 'ANALISTA_CUMPLIMIENTO', 'op-1')
  })
  afterEach(() => {
    http.verify()
    document.body.replaceChildren()
  })

  async function abrir() {
    const f = TestBed.createComponent(PantallaDeCuentaDestino)
    f.componentRef.setInput('cuenta', FILA)
    document.body.append(f.nativeElement as HTMLElement)
    f.detectChanges()
    await f.whenStable()
    return { f, el: f.nativeElement as HTMLElement }
  }

  /** El primer pedido falla: queda a la vista el botón para pedir los datos. */
  async function sinDatos(f: Awaited<ReturnType<typeof abrir>>['f'], codigo = 'AP-GW-503', status = 503) {
    http.expectOne(URL).flush({ codigo, mensaje: 'crudo', trazaId: 't' }, { status, statusText: 'x' })
    await f.whenStable()
  }

  it('correcto: los datos que llegan solos al abrir no sacan el foco del título', async () => {
    const { f, el } = await abrir()
    const titulo = el.querySelector('h1') as HTMLElement
    titulo.setAttribute('tabindex', '-1')
    titulo.focus()
    await mirar(f, http)
    expect(el.querySelector('[data-testid=datos-de-la-cuenta]')).toBeTruthy()
    expect(document.activeElement).toBe(titulo)
  })

  it('correcto: al pedirlos con el botón el foco queda en los datos', async () => {
    const { f, el } = await abrir()
    await sinDatos(f)
    boton(el, T.mirar)!.focus()
    await mirar(f, http)
    expect(document.activeElement).toBe(el.querySelector('[data-testid=datos-de-la-cuenta]'))
  })

  it('límite: si la persona ya pasó a otro campo mientras se buscaba, el foco no se le quita', async () => {
    const { f, el } = await abrir()
    await sinDatos(f)
    boton(el, T.mirar)!.click()
    const motivo = el.querySelector('textarea') as HTMLTextAreaElement
    motivo.focus()
    http.expectOne(URL).flush(vista)
    await f.whenStable()
    expect(el.querySelector('[data-testid=datos-de-la-cuenta]')).toBeTruthy()
    expect(document.activeElement).toBe(motivo)
  })

  it('límite: la cuenta cambió (409 AP-CU18-20): el foco va al aviso', async () => {
    const { f, el } = await abrir()
    await mirar(f, http)
    llenar(f, { decision: 'VERIFICADA', motivo: MOTIVO, codigo: CODIGO })
    f.componentInstance['enviar']()
    firmarCuenta(http)
    http.expectOne(URL).flush({ codigo: 'AP-CU18-20', mensaje: 'crudo', trazaId: 't' }, { status: 409, statusText: 'x' })
    await f.whenStable()
    const aviso = el.querySelector('[data-foco=aviso]')
    expect(aviso?.textContent).toContain(T.errores.cambio)
    expect(document.activeElement).toBe(aviso)
    expect(await axe(el)).toHaveNoViolations()
  })

  it('inválido: si al pedirlos con el botón fallan, el error recibe el foco', async () => {
    const { f, el } = await abrir()
    await sinDatos(f)
    boton(el, T.mirar)!.focus()
    boton(el, T.mirar)!.click()
    await sinDatos(f, 'AP-CU18-04', 404)
    const error = el.querySelector('[data-foco=mirada]')
    expect(error?.textContent).toContain(T.errores.noExiste)
    expect(document.activeElement).toBe(error)
  })

  it('correcto: en una revisión dice el motivo del rechazo y qué cambió, sin lo que quedó igual', async () => {
    const { f, el } = await abrir()
    await mirar(f, http, { ...EN_REVISION, rechazoPrevio: { motivo: 'No coincide el banco', entidadFinanciera: 'Banco de prueba', tipoCuenta: 'AHORRO', moneda: 'BOB' } })
    const previo = el.querySelector('[data-testid=rechazo-previo]') as HTMLElement
    expect(previo.textContent).toContain('No coincide el banco')
    expect(previo.textContent).toMatch(/Banco o billetera:.*antes Banco de prueba,.*ahora Otro banco\./)
    expect(previo.textContent).toMatch(/Moneda:.*antes Bolivianos,.*ahora Dólares\./)
    expect(previo.querySelectorAll('li')).toHaveLength(2)
    expect(await axe(el)).toHaveNoViolations()
  })

  it.each([
    [{ motivo: 'No coincide el banco', entidadFinanciera: 'Otro banco', tipoCuenta: 'AHORRO', moneda: 'USD' }, T.rechazoPrevio.igual],
    [{ motivo: 'No coincide el banco' }, T.rechazoPrevio.sinRegistro],
  ])('límite: si nada cambió, o no quedó registrado, lo dice', async (rechazoPrevio, texto) => {
    const { f, el } = await abrir()
    await mirar(f, http, { ...EN_REVISION, rechazoPrevio })
    expect(el.querySelector('[data-testid=rechazo-previo]')?.textContent).toContain(texto)
    expect(el.querySelectorAll('[data-testid=rechazo-previo] li')).toHaveLength(0)
  })

  it.each([
    ['los dos lados', 'Banco •••', 'Banco •••', 'USD', 0],
    ['los dos lados y otro cambio', 'Banco •••', 'Banco •••', 'BOB', 1],
    ['solo el de antes', 'Banco •••', 'Otro banco', 'USD', 1],
    ['solo el de ahora', 'Otro banco', 'Banco •••', 'USD', 1],
  ])('límite: con el banco tapado en %s, avisa que no se sabe y nunca dice que son los mismos', async (_, antes, ahora, moneda, cambios) => {
    const { f, el } = await abrir()
    await mirar(f, http, { ...EN_REVISION, entidadFinanciera: ahora, rechazoPrevio: { motivo: 'No coincide el banco', entidadFinanciera: antes, tipoCuenta: 'AHORRO', moneda } })
    const previo = el.querySelector('[data-testid=rechazo-previo]') as HTMLElement
    expect(previo.textContent).toContain(T.rechazoPrevio.tapado)
    expect(previo.textContent).not.toContain('son los mismos')
    expect(previo.querySelectorAll('li')).toHaveLength(cambios)
  })
})
