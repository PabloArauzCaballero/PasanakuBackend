import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { estabilizar, pulsar, texto } from '../compartido/pruebas.apoyo'
import type { ExcepcionDeSegregacion } from '../dominio/excepciones-de-segregacion'
import { EVIDENCIA_DE_PRUEBA, escribirCodigoDePrueba, verificarPasoDeSeguridad } from '../usuarios-internos/paso-de-seguridad.pruebas'
import { ModalAsignarRol } from '../usuarios-internos/modal-asignar-rol'
import { PantallaExcepciones } from './pantalla-excepciones'

const GW = 'http://gw/api/v1'
const U = '00000000-0000-4000-8000-000000000002'
const ID = '00000000-0000-4000-8000-000000000009'
const EXCEPCION: ExcepcionDeSegregacion = { id: ID, usuarioId: U, rolId: 'r2', rolCodigo: 'TESORERIA', usuarioNombre: 'Persona de prueba', pedidaPorNombre: 'Otra persona', estado: 'PENDIENTE', motivo: 'Cierre de fin de mes', pedidaPor: 'u-1', pedidaEn: '2026-12-27T12:00:00Z', venceEn: '2030-01-01T12:00:00Z' }

function escribir(raiz: Element, valor: string): void {
  const t = raiz.querySelector('textarea') as HTMLTextAreaElement
  t.value = valor
  t.dispatchEvent(new Event('input'))
}
function elegirEn(raiz: Element, etiqueta: string, valor: string): void {
  const campo = Array.from(raiz.querySelectorAll('ap-lista-de-opciones')).find((x) => texto(x.querySelector('label')).startsWith(etiqueta))!
  const s = campo.querySelector('select') as HTMLSelectElement
  s.value = valor
  s.dispatchEvent(new Event('change'))
}

describe('Excepciones de segregación (CU-08)', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => http.verify())

  async function abrir(permisos: string[]) {
    TestBed.inject(Sesion).abrir('token', permisos, 'OPERADOR')
    const f = TestBed.createComponent(PantallaExcepciones)
    f.detectChanges()
    return { f, el: f.nativeElement as HTMLElement, pedido: http.expectOne(`${GW}/roles/excepciones`) }
  }

  it('cargando y vacío: dice qué pasa y dónde se piden', async () => {
    const { f, el, pedido } = await abrir(['SEGREGACION_EXCEPCION_APROBAR'])
    expect(el.querySelector('li')).toBeNull()
    pedido.flush([])
    await estabilizar(f)
    expect(texto(el)).toContain('No hay excepciones pendientes ni vigentes')
  })

  it('error: no muestra el texto crudo del servidor', async () => {
    const { f, el, pedido } = await abrir(['SEGREGACION_EXCEPCION_APROBAR'])
    pedido.flush({ mensaje: 'stacktrace crudo' }, { status: 500, statusText: 'Error' })
    await estabilizar(f)
    expect(el.querySelector('ap-estado-de-error')).not.toBeNull()
    expect(texto(el)).not.toContain('stacktrace crudo')
  })

  it('sin el permiso de aprobar se ve la lista y no los botones', async () => {
    const { f, el, pedido } = await abrir([])
    pedido.flush([EXCEPCION])
    await estabilizar(f)
    expect(texto(el)).toContain('Cierre de fin de mes')
    expect(texto(el)).not.toContain('Aprobar')
  })

  it('la segunda persona aprueba con motivo y segundo factor, una sola vez', async () => {
    const { f, el, pedido } = await abrir(['SEGREGACION_EXCEPCION_APROBAR'])
    pedido.flush([EXCEPCION])
    await estabilizar(f)
    pulsar(el, 'Aprobar')
    await estabilizar(f)
    const d = el.querySelector('dialog[open]') as HTMLElement
    escribir(d, 'Revisado con la jefatura')
    escribirCodigoDePrueba(d)
    await estabilizar(f)
    const boton = pulsar(d, 'Aprobar excepción')
    f.detectChanges()
    boton.click()
    verificarPasoDeSeguridad(http, GW, { acto: 'APROBAR_SOLICITUD_DE_ROL', recurso: ID })
    const req = http.expectOne(`${GW}/roles/excepciones/${ID}/aprobacion`)
    expect(req.request.body).toEqual({ motivo: 'Revisado con la jefatura', evidenciaMfa: EVIDENCIA_DE_PRUEBA })
    req.flush({ ...EXCEPCION, estado: 'APROBADA' })
    f.detectChanges()
    http.expectOne(`${GW}/roles/excepciones`).flush([])
    await estabilizar(f)
    expect(texto(el)).toContain('quedó aprobada')
  })

  it('al asignar: muestra el conflicto antes de enviar y pide la excepción con motivo y plazo', async () => {
    const f = TestBed.createComponent(ModalAsignarRol)
    f.componentRef.setInput('usuarioId', U)
    f.detectChanges()
    const el = f.nativeElement as HTMLElement
    http.expectOne(`${GW}/roles?asignablesAPersonalInterno=true`).flush([{ id: 'r2', codigo: 'TESORERIA', nombre: 'Tesorería', ambito: 'INTERNO', esSistema: true, permisos: ['X'] }])
    await estabilizar(f)
    elegirEn(el, 'Rol', 'r2')
    f.detectChanges()
    http.expectOne(`${GW}/roles/excepciones/conflicto?usuarioId=${U}&rolId=r2`).flush({ admiteExcepcion: true, pares: [{ permisoUno: 'ENTREGA_AUTORIZAR', permisoOtro: 'ENTREGA_EJECUTAR', admiteExcepcion: true }] })
    await estabilizar(f)
    expect(texto(el)).toContain('ENTREGA_AUTORIZAR con ENTREGA_EJECUTAR')
    pulsar(el, 'Pedir excepción temporal')
    await estabilizar(f)
    const d = el.querySelector('dialog[open]') as HTMLElement
    elegirEn(d, 'Plazo', '4')
    escribir(d, 'Cierre de fin de mes')
    escribirCodigoDePrueba(d)
    await estabilizar(f)
    pulsar(d, 'Pedir excepción')
    verificarPasoDeSeguridad(http, GW, { acto: 'ASIGNAR_ROL', recurso: U })
    const req = http.expectOne(`${GW}/roles/excepciones`)
    expect(req.request.body).toEqual({ usuarioId: U, rolId: 'r2', venceEn: expect.any(String), motivo: 'Cierre de fin de mes', evidenciaMfa: EVIDENCIA_DE_PRUEBA })
    req.flush(EXCEPCION)
    await estabilizar(f)
    expect(texto(el)).toContain('Todavía no tiene el rol')
  })
})
