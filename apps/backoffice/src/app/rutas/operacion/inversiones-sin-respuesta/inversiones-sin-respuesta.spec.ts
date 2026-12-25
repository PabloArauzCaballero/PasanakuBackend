import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, configurar, GW, responder, texto } from '../comun/bandeja.apoyo'
import { InversionesSinRespuesta } from './inversiones-sin-respuesta'
import { textosSinRespuesta as T } from './textos'

const URL = `${GW}/inversiones/ordenes-sin-respuesta`
const YO = 'aaaaaaaa-0000-4000-8000-000000000001'
const OTRA = 'aaaaaaaa-0000-4000-8000-000000000002'
const ORDEN = 'dddddddd-0000-4000-8000-000000000001'
const CIERRE = 'dddddddd-0000-4000-8000-000000000007'
const MOTIVO = 'El aliado respondió por nota escrita'
const FILA = {
  ordenId: ORDEN,
  titularId: OTRA,
  productoCodigo: 'DPF-180',
  tipoDeProducto: 'DPF',
  monto: { monto: '1000.00', moneda: 'BOB' },
  estado: 'INCIERTA',
  creadaEn: '2026-12-24T10:00:00Z',
  horas: 30,
  consultas: 9,
  proximaConsulta: '2026-12-25T17:00:00Z',
  ultimoResultado: 'SIN_RESPUESTA',
  seCierraAMano: true,
}
const cierre = (mas: object = {}) => ({ cierreId: CIERRE, ordenId: ORDEN, desenlace: 'NO_INVERTIDA', comprobante: 'NOTA-77', motivo: MOTIVO, estado: 'SOLICITADA', solicitadaPor: OTRA, solicitadaEn: '2026-12-25T12:00:00Z', ...mas })
const PEDIDA = { ...FILA, cierre: cierre() }

/** Condición 150 · **[UI contra HTTP simulado: contrato real de inversiones 1.4.0]**. */
describe('InversionesSinRespuesta · mirar, pedir el cierre y decidirlo', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function con(...ordenes: object[]): Promise<ComponentFixture<InversionesSinRespuesta>> {
    TestBed.inject(Sesion).abrir('t', ['TESORERIA_OPERAR'], 'r', YO)
    const f = TestBed.createComponent(InversionesSinRespuesta)
    f.detectChanges()
    await f.whenStable()
    await responder(f, http.expectOne((r) => r.url === URL), { ordenes, total: ordenes.length })
    return f
  }
  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const enFila = (f: ComponentFixture<unknown>, accion: string) => raiz(f).querySelector<HTMLButtonElement>(`button[aria-label^="${accion}, orden"]`)
  const enDialogo = (f: ComponentFixture<unknown>, nombre: string) =>
    [...raiz(f).querySelectorAll<HTMLButtonElement>('ap-dialogo button')].find((b) => b.textContent?.trim() === nombre)!
  const abrir = async (f: ComponentFixture<unknown>, accion: string) => {
    enFila(f, accion)!.click()
    await asentar(f)
  }
  const escribir = (f: ComponentFixture<unknown>, etiqueta: string, valor: string) => {
    const l = [...raiz(f).querySelectorAll('ap-dialogo label')].find((x) => x.textContent?.trim().startsWith(etiqueta)) as HTMLLabelElement
    const c = (l.control ?? raiz(f).querySelector(`#${l.htmlFor}`)) as HTMLInputElement
    c.value = valor
    c.dispatchEvent(new Event('input'))
    f.detectChanges()
  }
  const elegir = (f: ComponentFixture<unknown>, valor: string) => {
    raiz(f).querySelector<HTMLInputElement>(`input[type=radio][value=${valor}]`)!.dispatchEvent(new Event('change'))
    f.detectChanges()
  }

  it('correcto: pide el cierre de una inversión hecha con los datos del comprobante, una sola vez y con su clave', async () => {
    const f = await con(FILA)
    expect(texto(f)).toContain('30 horas')
    expect(texto(f)).toContain(T.resultados['SIN_RESPUESTA'])
    await abrir(f, T.cerrar)
    elegir(f, 'CONFIRMADA')
    escribir(f, T.dialogoPedir.comprobante, ' NOTA-77 ')
    escribir(f, T.dialogoPedir.transaccion, 'TX-1')
    escribir(f, T.dialogoPedir.posicionExterna, 'POS-1')
    escribir(f, T.dialogoPedir.constitucion, '2026-12-24')
    escribir(f, T.dialogoPedir.vencimiento, '2027-06-22')
    escribir(f, T.dialogoPedir.motivo, MOTIVO)
    enDialogo(f, T.dialogoPedir.accion).click()
    enDialogo(f, T.dialogoPedir.accion).click()
    const p = http.expectOne(`${GW}/inversiones/ordenes/${ORDEN}/cierres`)
    expect(p.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(p.request.body).toEqual({
      desenlace: 'CONFIRMADA',
      comprobante: 'NOTA-77',
      motivo: MOTIVO,
      confirmacion: { transaccion: 'TX-1', posicionExterna: 'POS-1', monto: FILA.monto, constitucion: '2026-12-24', vencimiento: '2027-06-22' },
    })
    await responder(f, p, cierre({ solicitadaPor: YO }), 201)
    await responder(f, http.expectOne((r) => r.url === URL), { ordenes: [{ ...FILA, cierre: cierre({ solicitadaPor: YO }) }], total: 1 })
    expect(texto(f)).toContain(T.recibos['pedido'])
    expect(texto(f)).toContain(T.laPediste)
    expect(enFila(f, T.autorizar)).toBeNull()
    expect(document.activeElement).toBe(raiz(f).querySelector('.resultado'))
  })

  it('correcto: la segunda persona ve comprobante, importe y efecto, y autoriza', async () => {
    const f = await con(PEDIDA)
    await abrir(f, T.autorizar)
    const dice = [...raiz(f).querySelectorAll('ap-dialogo-de-decision dd')].map((d) => d.textContent?.trim())
    expect(dice).toContain('NOTA-77')
    expect(dice).toContain(T.desenlaces['NO_INVERTIDA'])
    expect(texto(f)).toContain(T.dialogoAutorizar.efecto['NO_INVERTIDA'])
    enDialogo(f, T.dialogoAutorizar.accion).click()
    await responder(f, http.expectOne(`${GW}/inversiones/cierres/${CIERRE}/autorizacion`), cierre({ estado: 'APLICADA', resueltaPor: YO }))
    await responder(f, http.expectOne((r) => r.url === URL), { ordenes: [], total: 0 })
    expect(texto(f)).toContain(T.recibos['NO_INVERTIDA'])
    expect(texto(f)).toContain(T.vacio)
  })

  it('límite: el aliado contestó justo antes; se dice que se usó su respuesta', async () => {
    const f = await con(PEDIDA)
    await abrir(f, T.autorizar)
    enDialogo(f, T.dialogoAutorizar.accion).click()
    await responder(f, http.expectOne(`${GW}/inversiones/cierres/${CIERRE}/autorizacion`), cierre({ estado: 'DESCARTADA' }))
    await responder(f, http.expectOne((r) => r.url === URL), { ordenes: [], total: 0 })
    expect(texto(f)).toContain(T.recibos['contestoAntes'])
  })

  it('correcto: descartar pide un motivo y no autoriza nada', async () => {
    const f = await con(PEDIDA)
    await abrir(f, T.descartar)
    enDialogo(f, T.dialogoDescartar.accion).click()
    f.detectChanges()
    expect(texto(f)).toContain(T.falta.motivo)
    escribir(f, T.dialogoDescartar.etiqueta, 'Se pidió sobre otra orden')
    enDialogo(f, T.dialogoDescartar.accion).click()
    const p = http.expectOne(`${GW}/inversiones/cierres/${CIERRE}/descarte`)
    expect(p.request.body).toEqual({ motivo: 'Se pidió sobre otra orden' })
    await responder(f, p, cierre({ estado: 'DESCARTADA', resueltaPor: YO }))
    await responder(f, http.expectOne((r) => r.url === URL), { ordenes: [FILA], total: 1 })
    expect(texto(f)).toContain(T.recibos['descartado'])
  })

  it.each([
    ['antes de las 24 horas no se cierra', { ...FILA, seCierraAMano: false, horas: 5 }, T.todaviaNo],
    ['la confirmada sin cobrar la sigue el sistema', { ...FILA, estado: 'POR_COBRAR', seCierraAMano: false }, T.soloSistema],
    ['la confirmada tarde avisa que no se cobró', { ...FILA, estado: 'RECHAZADA', seCierraAMano: false, cierre: cierre({ estado: 'APLICADA', confirmadaTardeEn: '2026-12-25T15:00:00Z' }) }, 'No se cobró nada'],
    ['la que el aliado tiene en trámite no figura sin respuesta', { ...FILA, seCierraAMano: false, ultimoResultado: 'EN_TRAMITE' }, 'En trámite'],
  ])('límite: %s, sin botones', async (_n, fila, dice) => {
    const f = await con(fila)
    for (const a of [T.cerrar, T.autorizar, T.descartar]) expect(enFila(f, a)).toBeNull()
    expect(texto(f)).toContain(dice)
  })

  it('límite: la que nunca se envió solo se puede devolver', async () => {
    const f = await con({ ...FILA, estado: 'RETENIDA' })
    await abrir(f, T.cerrar)
    expect([...raiz(f).querySelectorAll<HTMLInputElement>('ap-dialogo input[type=radio]')].map((r) => r.value)).toEqual(['NO_INVERTIDA'])
  })

  it('inválido: sin datos no se envía, y cada falta va en su campo', async () => {
    const f = await con(FILA)
    await abrir(f, T.cerrar)
    enDialogo(f, T.dialogoPedir.accion).click()
    f.detectChanges()
    for (const falta of [T.falta.desenlace, T.falta.comprobante, T.falta.motivo]) expect(texto(f)).toContain(falta)
    http.expectNone(`${GW}/inversiones/ordenes/${ORDEN}/cierres`)
  })

  it.each([
    ['AP-CU122-02', 422, T.errores.noCoincide],
    ['AP-CU122-10', 422, T.errores.mismaPersona],
    ['AP-SEG-01', 403, T.errores.sinPermiso],
  ])('inválido: %s se explica en el diálogo, que sigue abierto', async (codigo, estado, dice) => {
    const f = await con(PEDIDA)
    await abrir(f, T.autorizar)
    enDialogo(f, T.dialogoAutorizar.accion).click()
    await responder(f, http.expectOne(`${GW}/inversiones/cierres/${CIERRE}/autorizacion`), { codigo, mensaje: 'texto interno', trazaId: 't' }, estado)
    expect(texto(f)).toContain(dice)
    expect(texto(f)).not.toContain('texto interno')
  })

  it('inválido: si otra persona ya la resolvió se avisa y se vuelve a leer la lista', async () => {
    const f = await con(PEDIDA)
    await abrir(f, T.autorizar)
    enDialogo(f, T.dialogoAutorizar.accion).click()
    await responder(f, http.expectOne(`${GW}/inversiones/cierres/${CIERRE}/autorizacion`), { codigo: 'AP-CU122-09', mensaje: 'x', trazaId: 't' }, 422)
    await responder(f, http.expectOne((r) => r.url === URL), { ordenes: [], total: 0 })
    expect(texto(f)).toContain(T.errores.cambio)
  })

  it('inválido: 403 al listar dice que falta el permiso', async () => {
    TestBed.inject(Sesion).abrir('t', [], 'r', YO)
    const f = TestBed.createComponent(InversionesSinRespuesta)
    f.detectChanges()
    await responder(f, http.expectOne((r) => r.url === URL), { codigo: 'AP-SEG-01', mensaje: 'x' }, 403)
    expect(texto(f)).toContain(T.denegado)
  })

  it('accesible con el diálogo abierto y los errores a la vista', async () => {
    const f = await con(FILA)
    await abrir(f, T.cerrar)
    elegir(f, 'CONFIRMADA')
    enDialogo(f, T.dialogoPedir.accion).click()
    await asentar(f)
    expect((await axe(raiz(f))).violations).toEqual([])
  })
})
