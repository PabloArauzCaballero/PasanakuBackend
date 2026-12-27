import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { CuentaEnColaEstadoEnum as Estado, CuentaEnColaMotivoNoPuedeDecidirEnum as Motivo } from 'clientes/angular/entregas/model/cuentaEnCola'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { boton, CODIGO, CUENTA, FILA, firmarCuenta, GW, HUELLA, llenar, mirar, MOTIVO, URL, URL_LISTA } from './cuenta-destino.pruebas'
import type { CuentaPorVerificar } from './dominio/cuentas-por-verificar'
import { PantallaDeCuentasPorVerificar } from './pantalla-de-cuentas-por-verificar'
import { textosCuentaDestino as F, textosCuentasPorVerificar as T } from './textos'

const otra = (n: number, cambios: Partial<CuentaPorVerificar> = {}): CuentaPorVerificar => ({ ...FILA, cuentaId: `c0ffee00-1111-4222-8333-${String(n).padStart(12, '0')}`, titularNombre: `Titular ${n}`, ...cambios })

/** CU-18 · la cola de cuentas destino **[UI contra HTTP simulado: doble de `listarCuentasPorVerificar`]**. Tres niveles. */
describe('PantallaDeCuentasPorVerificar · la cola y la decisión', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['VERIFICACION_RESOLVER'], 'ANALISTA_CUMPLIMIENTO', 'op-1')
  })
  afterEach(() => http.verify())

  async function asentar(f: ComponentFixture<unknown>): Promise<void> {
    await new Promise((r) => setTimeout(r, 0))
    await f.whenStable()
    f.detectChanges()
  }
  const pedido = () => http.expectOne((r) => r.url === URL_LISTA)
  async function abrir(cuerpo: object, estado = 200) {
    const f = TestBed.createComponent(PantallaDeCuentasPorVerificar)
    f.detectChanges()
    pedido().flush(cuerpo, { status: estado, statusText: 'x' })
    await asentar(f)
    return { f, el: f.nativeElement as HTMLElement }
  }

  it('correcto: muestra las cuentas en el orden del servidor, con banco, número enmascarado y desde cuándo esperan', async () => {
    const { el } = await abrir({ items: [otra(2, { enEsperaDesde: undefined }), otra(1, { estado: Estado.EnRevision })] })
    const filas = [...el.querySelectorAll('tbody tr')].map((x) => x.textContent ?? '')
    expect(filas).toHaveLength(2)
    expect(filas[0]).toContain('Titular 2')
    expect(filas[0]).toContain(T.sinFecha) // no se inventa una fecha
    expect(filas[1]).toContain('Banco de prueba · Caja de ahorro · BOB')
    expect(filas[1]).toContain('******6677')
    expect(filas[1]).toContain('Pidió revisión')
    expect(await axe(el)).toHaveNoViolations()
  })

  it('límite: con teclado, el foco va al título del formulario al abrirlo y al de la lista al volver', async () => {
    const { f, el } = await abrir({ items: [FILA] })
    document.body.appendChild(el)
    try {
      boton(el, T.decidir)!.click()
      await asentar(f)
      await mirar(f, http)
      expect(document.activeElement?.tagName).toBe('H1')
      expect(document.activeElement?.textContent).toContain(F.titulo)
      boton(el, F.volver)!.click()
      await asentar(f)
      expect(document.activeElement?.textContent).toContain(T.titulo)
      pedido().flush({ items: [FILA] })
      await asentar(f)
    } finally {
      el.remove()
    }
  })

  it('correcto: decide la cuenta de la fila sin escribir identificador, y al volver la lista se pide de nuevo', async () => {
    const { f, el } = await abrir({ items: [FILA] })
    boton(el, T.decidir)!.click()
    f.detectChanges()
    expect(el.textContent).toContain(F.titulo)
    await mirar(f, http)
    llenar(f, { decision: 'VERIFICADA', motivo: MOTIVO, codigo: CODIGO })
    boton(el, F.confirmar.VERIFICADA)!.click()
    f.detectChanges()
    boton(el.querySelector('dialog[open]') as HTMLElement, F.confirmar.VERIFICADA)!.click()
    firmarCuenta(http)
    const decision = http.expectOne(URL)
    expect(decision.request.body.huellaRevisada).toBe(HUELLA)
    decision.flush({ cuentaId: CUENTA, verificacionId: 'v1', estado: 'VERIFICADA', disponibleDesde: null, esNueva: true })
    await asentar(f)
    boton(el, F.otra)!.click()
    f.detectChanges()
    pedido().flush({ items: [] })
    await asentar(f)
    expect(el.textContent).toContain(T.vacio)
    expect(el.textContent).toContain(T.explicacionVacio)
  })

  it('límite: en su propia cuenta y en la que rechazó no hay botón, dice por qué', async () => {
    const { el } = await abrir({ items: [otra(1, { motivoNoPuedeDecidir: Motivo.Titular }), otra(2, { estado: Estado.EnRevision, motivoNoPuedeDecidir: Motivo.LaRechazo })] })
    expect(boton(el, T.decidir)).toBeUndefined()
    expect(el.textContent).toContain(T.noPuede.TITULAR)
    expect(el.textContent).toContain(T.noPuede.LA_RECHAZO)
  })

  it('límite: la página que termina entre cuentas sin fecha avanza solo con el id', async () => {
    const f = TestBed.createComponent(PantallaDeCuentasPorVerificar)
    f.detectChanges()
    const primera = pedido()
    expect(primera.request.params.get('limite')).toBe('10')
    primera.flush({ items: Array.from({ length: 10 }, (_, i) => otra(i, { enEsperaDesde: undefined })), proximoId: 'id-10' })
    await asentar(f)
    ;(f.nativeElement as HTMLElement).querySelectorAll('button').forEach((b) => (b.textContent ?? '').includes('Siguiente') && b.click())
    f.detectChanges()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDeId')).toBe('id-10')
    expect(segunda.request.params.has('despuesDeFecha')).toBe(false)
    segunda.flush({ items: [otra(11)] })
    await asentar(f)
    expect(f.nativeElement.textContent).toContain('Titular 11')
  })

  it('inválido: un 500 no pasa por cola vacía, no muestra el texto crudo y se puede reintentar', async () => {
    const { f, el } = await abrir({ codigo: 'AP-SIS-01', mensaje: 'CRUDO', trazaId: 't' }, 500)
    expect(el.textContent).not.toContain(T.vacio)
    expect(el.textContent).not.toContain('CRUDO')
    boton(el, 'Volver a intentar')!.click()
    f.detectChanges()
    pedido().flush({ items: [FILA] })
    await asentar(f)
    expect(el.textContent).toContain('Titular Sintético')
  })

  it('inválido: un 403 dice que falta el permiso, no que no hay cuentas', async () => {
    const { el } = await abrir({ codigo: 'AP-SEG-01', mensaje: 'x', trazaId: 't' }, 403)
    expect(el.textContent).toContain(T.denegado)
    expect(el.textContent).not.toContain(T.vacio)
  })
})
