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
const BASE = (ejemploDe('nucleo-financiero', 'listarRetirosPendientes', 'ok').cuerpo as { items: RetiroPendiente[] }).items[0]!
const con = (liberacion: string) => ({ ...BASE, de: 'NEGOCIO', estado: 'AUTORIZADA', noAntesDe: undefined, liberacion }) as RetiroPendiente

/** CU-145 · R-PUB-54 · firmar sin documento comparable. **[UI contra HTTP simulado, con el contrato generado]**. */
describe('RetirosPendientes · declarar que no se tiene relación', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const lista = () => http.expectOne((r) => r.url === URL)
  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const enDialogo = (f: ComponentFixture<unknown>, rotulo: string) => [...raiz(f).querySelectorAll<HTMLButtonElement>('ap-dialogo button')].find((b) => b.textContent?.trim() === rotulo)
  const firmar = (f: ComponentFixture<unknown>) => enDialogo(f, L.firmar)!
  const TITULAR = `${URL}/${BASE.ordenId}/titular`
  async function abrirPagina(): Promise<ComponentFixture<RetirosPendientes>> {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER', 'TESORERIA_OPERAR'])
    await responder(f, lista(), { items: [con('FALTA_PROPONER')], proximoDespuesDe: null, proximoDespuesDeId: null })
    return f
  }
  const botonDeDeclarar = (f: ComponentFixture<unknown>) => enDialogo(f, L.sinRelacion.accion)
  const SOCIO = '11111111-1111-4111-8111-111111111111'
  async function rechazadoPorFaltarDeclaracion() {
    const f = await abrirPagina()
    raiz(f).querySelector<HTMLButtonElement>(`button[aria-label^="${L.acciones.proponer}, retiro"]`)!.click()
    f.detectChanges()
    http.expectOne(TITULAR).flush({ ordenId: BASE.ordenId, titular: 'Negocio de Prueba SRL', socioId: SOCIO })
    f.detectChanges()
    raiz(f).querySelector<HTMLInputElement>('ap-dialogo input[type=checkbox]')!.click()
    f.detectChanges()
    firmar(f).click()
    await responder(f, http.expectOne(PROPONER), { codigo: 'AP-CU11-29', mensaje: 'x' }, 422)
    return f
  }

  it('correcto: si falta la declaración, dice cómo seguir, la declara una sola vez y deja firmar', async () => {
    const f = await rechazadoPorFaltarDeclaracion()
    expect(texto(f)).toContain(L.errores.faltaDeclarar)
    botonDeDeclarar(f)!.click()
    botonDeDeclarar(f)?.click()
    const p = http.expectOne(`${GW}/socios/${SOCIO}/declaraciones-sin-vinculo`)
    expect(p.request.body).toEqual({ declaroNoTenerRelacion: true })
    await responder(f, p, { socioId: SOCIO, venceEn: '2027-12-30T00:00:00Z' }, 201)
    expect(texto(f)).toContain(L.sinRelacion.hecha)
    expect(botonDeDeclarar(f)).toBeUndefined()
    firmar(f).click()
    await responder(f, http.expectOne(PROPONER), { firmados: 1 })
    await responder(f, lista(), { items: [con('PROPUESTA')] })
  })

  it.each([
    ['figura como parte', 'AP-CU145-17', 409, L.sinRelacion.parte],
    ['el servidor falla', 'AP-CU00-00', 500, L.sinRelacion.fallo],
  ])('inválido: si al declarar %s, lo dice y no pierde el diálogo', async (_n, codigo, estado, dice) => {
    const f = await rechazadoPorFaltarDeclaracion()
    botonDeDeclarar(f)!.click()
    await responder(f, http.expectOne(`${GW}/socios/${SOCIO}/declaraciones-sin-vinculo`), { codigo, mensaje: 'x' }, estado)
    expect(texto(f)).toContain(dice)
    expect(botonDeDeclarar(f)).toBeDefined()
  })

  it('límite: el diálogo con la declaración no tiene faltas de accesibilidad', async () => {
    const f = await rechazadoPorFaltarDeclaracion()
    expect((await axe(raiz(f))).violations).toEqual([])
  })
})
