import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { ejemploDe } from '@aportaya/simulado'
import { configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import type { RetiroPendiente } from './dominio/cu11-retiros-pendientes'
import { RetirosPendientes } from './retiros-pendientes'
import { textosRetiros } from './textos'

const L = textosRetiros.liberacion
const URL = `${GW}/contabilidad/retiros-pendientes`
const PROPONER = `${URL}/liberaciones`
const AUTORIZAR = `${URL}/liberaciones/autorizacion`
const TESORERIA = ['AUDITORIA_LEER', 'TESORERIA_OPERAR']
const BASE = (ejemploDe('nucleo-financiero', 'listarRetirosPendientes', 'ok').cuerpo as { items: RetiroPendiente[] }).items[0]!
const con = (liberacion: string, cambios: object = {}) => ({ ...BASE, de: 'NEGOCIO', estado: 'AUTORIZADA', noAntesDe: undefined, liberacion, ...cambios }) as RetiroPendiente

/** CU-149 · las dos firmas que liberan un retiro de negocio. **[UI contra HTTP simulado, con el contrato generado]**. */
describe('RetirosPendientes · liberar con dos firmas', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const lista = () => http.expectOne((r) => r.url === URL)
  async function abrirPagina(permisos: string[], ...items: RetiroPendiente[]): Promise<ComponentFixture<RetirosPendientes>> {
    const f = await montar(RetirosPendientes, permisos)
    await responder(f, lista(), { items, proximoDespuesDe: null, proximoDespuesDeId: null })
    return f
  }
  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const enFila = (f: ComponentFixture<unknown>, accion: string) => raiz(f).querySelector<HTMLButtonElement>(`button[aria-label^="${accion}, retiro"]`)
  const firmar = (f: ComponentFixture<unknown>) => [...raiz(f).querySelectorAll<HTMLButtonElement>('ap-dialogo button')].find((b) => b.textContent?.trim() === L.firmar)!
  const casilla = (f: ComponentFixture<unknown>) => raiz(f).querySelector<HTMLInputElement>('ap-dialogo input[type=checkbox]')!
  const TITULAR = `${URL}/${BASE.ordenId}/titular`
  const abrirSinTitular = (f: ComponentFixture<unknown>, accion: string) => {
    enFila(f, accion)!.click()
    f.detectChanges()
  }
  const abrir = (f: ComponentFixture<unknown>, accion: string) => {
    abrirSinTitular(f, accion)
    http.expectOne(TITULAR).flush({ ordenId: BASE.ordenId, titular: 'Negocio de Prueba SRL' })
    f.detectChanges()
  }
  const declarar = (f: ComponentFixture<unknown>) => {
    casilla(f).click()
    f.detectChanges()
  }

  it.each([
    ['la primera', 'FALTA_PROPONER', 'proponer', PROPONER],
    ['la segunda', 'PROPUESTA', 'autorizar', AUTORIZAR],
  ] as const)('correcto: %s firma manda ese retiro una sola vez, con su declaración, y relee la lista', async (_n, estado, firma, url) => {
    const f = await abrirPagina(TESORERIA, con(estado))
    abrir(f, L.acciones[firma])
    expect(texto(f)).toContain(L[firma].descripcion)
    declarar(f)
    firmar(f).click()
    firmar(f).click()
    const p = http.expectOne(url)
    expect(p.request.body).toEqual({ ordenIds: [BASE.ordenId], declaroNoTenerParte: true })
    await responder(f, p, { firmados: 1 })
    await responder(f, lista(), { items: [con(firma === 'proponer' ? 'PROPUESTA' : 'LIBERADA')] })
    expect(texto(f)).toContain(L.hecho[firma])
    expect(document.activeElement).toBe(raiz(f).querySelector('.resultado'))
  })

  it('límite: sin declarar no se puede firmar, y al volver a abrir la declaración arranca sin marcar', async () => {
    const f = await abrirPagina(TESORERIA, con('FALTA_PROPONER'))
    abrir(f, L.acciones.proponer)
    expect(firmar(f).disabled || firmar(f).getAttribute('aria-disabled') === 'true').toBe(true)
    firmar(f).click()
    http.expectNone(PROPONER)
    declarar(f)
    ;[...raiz(f).querySelectorAll<HTMLButtonElement>('ap-dialogo button')].find((b) => b.textContent?.trim() === L.cancelar)!.click()
    f.detectChanges()
    abrir(f, L.acciones.proponer)
    expect(casilla(f).checked).toBe(false)
  })

  it.each([
    ['quien solo audita no firma', ['AUDITORIA_LEER'], 'FALTA_PROPONER', L.estados.FALTA_PROPONER],
    ['ya liberado', TESORERIA, 'LIBERADA', L.estados.LIBERADA],
    ['no hace falta', TESORERIA, 'NO_HACE_FALTA', L.estados.NO_HACE_FALTA],
  ])('límite: %s: sin botón y dice por qué', async (_n, permisos, estado, dice) => {
    const f = await abrirPagina(permisos, con(estado))
    expect(enFila(f, L.acciones.proponer)).toBeNull()
    expect(enFila(f, L.acciones.autorizar)).toBeNull()
    expect(texto(f)).toContain(dice)
  })

  it('límite: el que espera firmas no dice «ya puede salir»; el liberado sí', async () => {
    const espera = await abrirPagina(TESORERIA, con('PROPUESTA'))
    expect(texto(espera)).toContain(textosRetiros.esperaFirmas)
    expect(texto(espera)).not.toContain(textosRetiros.yaPuedeSalir)
    const liberado = await abrirPagina(TESORERIA, con('LIBERADA'))
    expect(texto(liberado)).toContain(textosRetiros.yaPuedeSalir)
  })

  it.each([
    ['otra persona', 422, 'AP-CU11-24', L.errores.otraPersona],
    ['publicidad no contesta', 503, 'AP-CU11-26', L.errores.sinComprobar],
    ['sin permiso', 403, 'AP-GW-403', L.errores.sinPermiso],
    ['falla del servidor', 500, 'AP-GW-500', L.errores.generico],
    ['la puerta no llegó', 502, 'AP-GW-502', L.errores.sinConfirmar],
    ['la puerta tardó', 504, 'AP-GW-504', L.errores.sinConfirmar],
    ['la firma anterior sigue en proceso', 409, 'AP-CU00-02', L.errores.enProceso],
  ])('inválido: %s se dice en el diálogo, sin el texto del servidor y sin perder la declaración', async (_n, estado, codigo, dice) => {
    const f = await abrirPagina(TESORERIA, con('PROPUESTA'))
    abrir(f, L.acciones.autorizar)
    declarar(f)
    firmar(f).click()
    await responder(f, http.expectOne(AUTORIZAR), { codigo, mensaje: 'crudo', trazaId: 't' }, estado)
    expect(raiz(f).querySelector('ap-dialogo [role=alert]')?.textContent).toContain(dice)
    expect(texto(f)).not.toContain('crudo')
    expect(casilla(f).checked).toBe(true)
    http.expectNone((r) => r.url === URL)
  })

  it('correcto: el titular no está en la lista, se pide al abrir y se ve antes de declarar', async () => {
    const f = await abrirPagina(TESORERIA, con('FALTA_PROPONER'))
    http.expectNone(TITULAR)
    abrir(f, L.acciones.proponer)
    expect(raiz(f).querySelector('ap-dialogo dl')?.textContent).toContain('Negocio de Prueba SRL')
  })

  it('inválido: sin ver el titular no se firma, aunque se declare', async () => {
    const f = await abrirPagina(TESORERIA, con('FALTA_PROPONER'))
    abrirSinTitular(f, L.acciones.proponer)
    declarar(f)
    firmar(f).click()
    http.expectOne(TITULAR).flush({}, { status: 503, statusText: 'x' })
    f.detectChanges()
    expect(texto(f)).toContain(L.sinTitular)
    firmar(f).click()
    http.expectNone(PROPONER)
  })

  it('límite: la propuesta propia no ofrece «Liberar» y dice que falta otra persona', async () => {
    const f = await abrirPagina(TESORERIA, con('PROPUESTA', { propuestaPropia: true }))
    expect(enFila(f, L.acciones.autorizar)).toBeNull()
    expect(texto(f)).toContain(L.propuestaPropia)
  })

  it('inválido: mientras envía no se cierra; si el navegador lo cierra igual, el rechazo se ve y se puede volver a abrir', async () => {
    const f = await abrirPagina(TESORERIA, con('PROPUESTA'))
    abrir(f, L.acciones.autorizar)
    declarar(f)
    firmar(f).click()
    f.detectChanges()
    const caja = raiz(f).querySelector<HTMLDialogElement>('ap-dialogo dialog')!
    caja.dispatchEvent(new Event('cancel', { cancelable: true }))
    f.detectChanges()
    expect(caja.hasAttribute('open')).toBe(true)
    caja.dispatchEvent(new Event('close'))
    f.detectChanges()
    await responder(f, http.expectOne(AUTORIZAR), { codigo: 'AP-CU11-24', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(raiz(f).querySelector('.resultado [role=alert]')?.textContent).toContain(L.errores.otraPersona)
    abrir(f, L.acciones.autorizar)
    expect(raiz(f).querySelector('ap-dialogo dialog')!.hasAttribute('open')).toBe(true)
  })

  it('inválido: si la propuesta cambió, cierra, avisa y relee la lista', async () => {
    const f = await abrirPagina(TESORERIA, con('PROPUESTA'))
    abrir(f, L.acciones.autorizar)
    declarar(f)
    firmar(f).click()
    await responder(f, http.expectOne(AUTORIZAR), { codigo: 'AP-CU11-23', mensaje: 'crudo', trazaId: 't' }, 422)
    await responder(f, lista(), { items: [con('FALTA_PROPONER')] })
    expect(texto(f)).toContain(L.errores.cambio)
  })

  it('accesibilidad: el diálogo abierto no tiene faltas de axe', async () => {
    const f = await abrirPagina(TESORERIA, con('FALTA_PROPONER'))
    abrir(f, L.acciones.proponer)
    expect((await axe(raiz(f))).violations).toEqual([])
  })
})
