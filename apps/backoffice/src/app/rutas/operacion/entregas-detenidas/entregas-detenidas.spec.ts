import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, configurar, GW, responder, texto } from '../comun/bandeja.apoyo'
import { EntregasDetenidas } from './entregas-detenidas'
import { textosDetenidas as T } from './textos'

const URL = `${GW}/entregas/automaticas/detenidas`
const YO = 'aaaaaaaa-0000-4000-8000-000000000001'
const OTRA = 'aaaaaaaa-0000-4000-8000-000000000002'
const PERIODO = 'dddddddd-0000-4000-8000-000000000001'
const RETOMA = `${GW}/entregas/automaticas/${PERIODO}/retoma`
const FALLIDA = { periodoId: PERIODO, grupoId: 'dddddddd-0000-4000-8000-000000000009', situacion: 'FALLIDA', motivo: 'AP-CU22-07', intentos: 0, desde: '2026-12-24T10:00:00Z' }
const PEDIDA = { ...FALLIDA, retomaPedidaPor: OTRA, retomaPedidaEn: '2026-12-25T10:00:00Z', motivoDeLaRetoma: 'Aportes corrigió el grupo' }
const ATASCADA = { ...FALLIDA, periodoId: PERIODO.replace(/1$/, '2'), situacion: 'ATASCADA', motivo: 'AP-CU22-06', intentos: 7, proximoIntentoEn: '2026-12-25T18:00:00Z' }

/** Condición 181 · **[UI contra HTTP simulado: contrato real de entregas 6.2.0]**. */
describe('EntregasDetenidas · listar, pedir y confirmar', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function con(permisos: string[], ...items: object[]): Promise<ComponentFixture<EntregasDetenidas>> {
    TestBed.inject(Sesion).abrir('t', permisos, 'r', YO)
    const f = TestBed.createComponent(EntregasDetenidas)
    f.detectChanges()
    await f.whenStable()
    await responder(f, http.expectOne((r) => r.url === URL), { items })
    return f
  }
  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const enFila = (f: ComponentFixture<unknown>, accion: string) => raiz(f).querySelector<HTMLButtonElement>(`button[aria-label^="${accion}, período"]`)
  const enDialogo = (f: ComponentFixture<unknown>, nombre: string) =>
    [...raiz(f).querySelectorAll<HTMLButtonElement>('ap-dialogo button')].find((b) => b.textContent?.trim() === nombre)!
  const abrir = (f: ComponentFixture<unknown>, accion: string) => {
    enFila(f, accion)!.click()
    f.detectChanges()
  }
  const escribir = (f: ComponentFixture<unknown>, valor: string) => {
    const a = raiz(f).querySelector('textarea')!
    a.value = valor
    a.dispatchEvent(new Event('input'))
    f.detectChanges()
  }

  it('correcto: Tesorería pide con su motivo, una sola vez, y la lista se vuelve a leer', async () => {
    const f = await con(['ENTREGA_EJECUTAR'], FALLIDA)
    expect(texto(f)).toContain(T.motivos['AP-CU22-07'])
    abrir(f, T.pedir)
    escribir(f, '  Aportes corrigió el grupo  ')
    enDialogo(f, T.dialogoPedir.accion).click()
    enDialogo(f, T.dialogoPedir.accion).click()
    const p = http.expectOne(RETOMA)
    expect(p.request.body).toEqual({ motivo: 'Aportes corrigió el grupo' })
    await responder(f, p, { periodoId: PERIODO, estado: 'PEDIDA' })
    await responder(f, http.expectOne((r) => r.url === URL), { items: [{ ...PEDIDA, retomaPedidaPor: YO }] })
    expect(texto(f)).toContain(T.pedida)
    expect(texto(f)).toContain(T.laPediste)
    expect(document.activeElement).toBe(raiz(f).querySelector('.resultado'))
  })

  it('correcto: Riesgos ve el motivo de quien la pidió y la confirma', async () => {
    const f = await con(['ENTREGA_AUTORIZAR'], PEDIDA)
    abrir(f, T.confirmar)
    expect(texto(f)).toContain('Motivo de quien lo pidió: «Aportes corrigió el grupo»')
    expect(raiz(f).querySelector('textarea')).toBeNull()
    expect([...raiz(f).querySelectorAll('ap-dialogo dd')].map((d) => d.textContent)).toEqual([PERIODO, FALLIDA.grupoId])
    enDialogo(f, T.dialogoConfirmar.accion).click()
    await responder(f, http.expectOne(`${RETOMA}/confirmacion`), { periodoId: PERIODO, estado: 'REABIERTA' })
    await responder(f, http.expectOne((r) => r.url === URL), { items: [] })
    expect(texto(f)).toContain(T.reabierta)
    expect(texto(f)).toContain(T.vacio)
  })

  it.each([
    ['una atascada la sigue el sistema', ['ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR'], ATASCADA, T.sigueSola],
    ['quien la pidió no la confirma', ['ENTREGA_AUTORIZAR'], { ...PEDIDA, retomaPedidaPor: YO }, T.laPediste],
    ['Tesorería no confirma', ['ENTREGA_EJECUTAR'], PEDIDA, T.esperaConfirmacion],
    ['Riesgos no pide', ['ENTREGA_AUTORIZAR'], FALLIDA, T.faltaPedirla],
    ['Auditoría solo mira', ['AUDITORIA_LEER'], FALLIDA, T.faltaPedirla],
  ])('límite: %s, sin botón', async (_n, permisos, fila, dice) => {
    const f = await con(permisos, fila)
    expect(enFila(f, T.pedir)).toBeNull()
    expect(enFila(f, T.confirmar)).toBeNull()
    expect(texto(f)).toContain(dice)
  })

  it('límite: la atascada dice cuántos intentos van y cuándo es el próximo; un motivo desconocido muestra su código', async () => {
    const f = await con(['ENTREGA_EJECUTAR'], ATASCADA, { ...FALLIDA, motivo: 'AP-CU99-01' })
    expect(texto(f)).toMatch(/7 intentos\. El próximo, .*2026/)
    expect(texto(f)).toContain(T.otroMotivo('AP-CU99-01'))
  })

  it('inválido: con un motivo corto no sale el pedido y el campo lo dice', async () => {
    const f = await con(['ENTREGA_EJECUTAR'], FALLIDA)
    abrir(f, T.pedir)
    escribir(f, 'corto')
    enDialogo(f, T.dialogoPedir.accion).click()
    f.detectChanges()
    http.expectNone(RETOMA)
    expect(texto(f)).toContain(T.dialogoPedir.corto)
  })

  it('inválido: un 500 se dice en el diálogo, sin el texto del servidor y sin perder lo escrito', async () => {
    const f = await con(['ENTREGA_EJECUTAR'], FALLIDA)
    abrir(f, T.pedir)
    escribir(f, 'Aportes corrigió el grupo')
    enDialogo(f, T.dialogoPedir.accion).click()
    await responder(f, http.expectOne(RETOMA), { codigo: 'X', mensaje: 'texto del servidor' }, 500)
    expect(texto(f)).toContain(T.errores.generico)
    expect(texto(f)).not.toContain('texto del servidor')
    expect(raiz(f).querySelector('textarea')!.value).toBe('Aportes corrigió el grupo')
  })

  it.each([
    [404, 'AP-CU22-27', T.errores.yaNoFallida],
    [409, 'AP-CU22-28', T.errores.conflicto],
  ])('inválido: un %i %s cierra el diálogo, lo dice y vuelve a leer la lista', async (estado, codigo, mensaje) => {
    const f = await con(['ENTREGA_AUTORIZAR'], PEDIDA)
    abrir(f, T.confirmar)
    enDialogo(f, T.dialogoConfirmar.accion).click()
    await responder(f, http.expectOne(`${RETOMA}/confirmacion`), { codigo, mensaje: 'x' }, estado)
    await responder(f, http.expectOne((r) => r.url === URL), { items: [] })
    expect(texto(f)).toContain(mensaje)
    expect(raiz(f).querySelector('[role=dialog], dialog[open]')).toBeNull()
  })

  it('inválido: 403 al listar dice que falta el permiso; el error de red ofrece reintentar', async () => {
    TestBed.inject(Sesion).abrir('t', ['ENTREGA_EJECUTAR'], 'r', YO)
    const f = TestBed.createComponent(EntregasDetenidas)
    f.detectChanges()
    await responder(f, http.expectOne((r) => r.url === URL), { codigo: 'AP-CU22-22', mensaje: 'x' }, 403)
    expect(texto(f)).toContain(T.denegado)
  })

  it('accesible con el diálogo abierto y un error a la vista', async () => {
    const f = await con(['ENTREGA_EJECUTAR'], FALLIDA)
    abrir(f, T.pedir)
    enDialogo(f, T.dialogoPedir.accion).click()
    await asentar(f)
    expect((await axe(raiz(f))).violations).toEqual([])
  })
})
