import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { estabilizar, pulsar, texto } from '../compartido/pruebas.apoyo'
import type { ElementoCatalogoOperativo } from '../dominio/catalogos-operativos'
import { ModalCambiarEstadoElemento } from './modal-cambiar-estado-elemento'
import { ModalElementoCatalogo } from './modal-elemento-catalogo'

/** Datos sintéticos (regla 97.6). */
const ELEMENTO: ElementoCatalogoOperativo = {
  id: 'elem-01', catalogoCodigo: 'CATALOGO_SINTETICO', codigo: 'ELEM_SINTETICO', nombre: 'Elemento sintético', descripcion: 'Descripción sintética.',
  activo: true, orden: 3, actualizadoEn: '2026-12-12T10:00:00Z', version: 4,
}
const URL = 'http://gw/api/v1/auditoria/catalogos/CATALOGO_SINTETICO/elementos'

function escribir(raiz: Element, etiqueta: string, valor: string) {
  const label = Array.from(raiz.querySelectorAll('label')).find((l) => texto(l).startsWith(etiqueta))!
  const control = (raiz.querySelector(`#${label.htmlFor}`) ?? label.querySelector('input, textarea')) as HTMLInputElement
  control.value = valor
  control.dispatchEvent(new Event('input'))
}

function errorDe(raiz: Element, etiqueta: string): string {
  const label = Array.from(raiz.querySelectorAll('label')).find((l) => texto(l).startsWith(etiqueta))!
  const control = raiz.querySelector(`#${label.htmlFor}`) as HTMLElement
  const ids = (control.getAttribute('aria-describedby') ?? '').split(' ').filter(Boolean)
  return control.getAttribute('aria-invalid') === 'true' ? ids.map((id) => texto(raiz.querySelector(`#${id}`))).join(' ') : ''
}

describe('ModalElementoCatalogo', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }] })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => http.verify())

  async function montar(elemento: ElementoCatalogoOperativo | null): Promise<{ f: ComponentFixture<ModalElementoCatalogo>; d: Element; guardados: ElementoCatalogoOperativo[] }> {
    const f = TestBed.createComponent(ModalElementoCatalogo)
    f.componentRef.setInput('catalogoCodigo', 'CATALOGO_SINTETICO')
    f.componentRef.setInput('elemento', elemento)
    const guardados: ElementoCatalogoOperativo[] = []
    f.componentInstance.guardado.subscribe((e) => guardados.push(e))
    const el = await estabilizar(f)
    return { f, d: el.querySelector('dialog[open]')!, guardados }
  }

  it('alta inválida: señala cada campo con su mensaje vinculado y no envía nada', async () => {
    const { f, d } = await montar(null)
    escribir(d, 'Código', 'minusculas no')
    await estabilizar(f)
    pulsar(d, 'Agregar')
    await estabilizar(f)
    expect(errorDe(d, 'Código')).toContain('mayúsculas')
    expect(errorDe(d, 'Nombre')).toContain('entre 2 y 120')
    expect(errorDe(d, 'Orden')).toContain('entre 0 y 9999')
    expect(errorDe(d, 'Motivo')).toContain('al menos 5')
    http.expectNone(URL)
  })

  it('alta: manda el POST, bloquea el doble envío y un 409 de código repetido queda en el campo con lo escrito intacto', async () => {
    const { f, d, guardados } = await montar(null)
    escribir(d, 'Código', 'NUEVO_SINTETICO')
    escribir(d, 'Nombre', 'Nuevo sintético')
    escribir(d, 'Descripción', 'Alta de prueba')
    escribir(d, 'Orden', '7')
    escribir(d, 'Motivo', 'Pedido de prueba')
    await estabilizar(f)
    pulsar(d, 'Agregar')
    await estabilizar(f)
    const confirmar = Array.from(d.querySelectorAll('button')).find((b) => texto(b) === 'Guardando…') as HTMLButtonElement
    expect(confirmar.disabled).toBe(true)
    const req = http.expectOne(URL)
    expect(req.request.method).toBe('POST')
    expect(req.request.body).toEqual({ codigo: 'NUEVO_SINTETICO', nombre: 'Nuevo sintético', descripcion: 'Alta de prueba', orden: 7, motivo: 'Pedido de prueba' })
    req.flush({ codigo: 'AP-CU130-11' }, { status: 409, statusText: 'Conflict' })
    await estabilizar(f)
    expect(errorDe(d, 'Código')).toContain('ya existe')
    expect((d.querySelector('input') as HTMLInputElement).value).toBe('NUEVO_SINTETICO')
    expect(guardados).toHaveLength(0)
  })

  it('edición: precarga los datos, no ofrece el código y manda el PUT con la versión leída', async () => {
    const { f, d, guardados } = await montar(ELEMENTO)
    expect(Array.from(d.querySelectorAll('label')).some((l) => texto(l).startsWith('Código'))).toBe(false)
    escribir(d, 'Nombre', 'Renombrado')
    escribir(d, 'Motivo', 'Corrección de nombre')
    await estabilizar(f)
    pulsar(d, 'Guardar cambios')
    const req = http.expectOne(`${URL}/elem-01`)
    expect(req.request.method).toBe('PUT')
    expect(req.request.body).toEqual({ nombre: 'Renombrado', descripcion: 'Descripción sintética.', orden: 3, version: 4, motivo: 'Corrección de nombre' })
    req.flush({ ...ELEMENTO, nombre: 'Renombrado', version: 5 })
    await estabilizar(f)
    expect(guardados.map((g) => g.version)).toEqual([5])
  })

  it('edición con versión vieja: explica que otra persona lo cambió y conserva lo escrito', async () => {
    const { f, d } = await montar(ELEMENTO)
    escribir(d, 'Nombre', 'Cambio pisado')
    escribir(d, 'Motivo', 'Corrección de nombre')
    await estabilizar(f)
    pulsar(d, 'Guardar cambios')
    http.expectOne(`${URL}/elem-01`).flush({ codigo: 'AP-CU130-12' }, { status: 409, statusText: 'Conflict' })
    await estabilizar(f)
    expect(texto(d.querySelector('ap-error-de-envio'))).toContain('Otra persona cambió este elemento')
    expect((d.querySelector('input') as HTMLInputElement).value).toBe('Cambio pisado')
  })
})

describe('ModalCambiarEstadoElemento · baja lógica', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }] })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => http.verify())

  it('avisa el efecto, exige motivo y manda el POST de baja; si ya estaba dado de baja lo explica', async () => {
    const f = TestBed.createComponent(ModalCambiarEstadoElemento)
    f.componentRef.setInput('catalogoCodigo', 'CATALOGO_SINTETICO')
    f.componentRef.setInput('elemento', ELEMENTO)
    f.componentRef.setInput('modo', 'baja')
    const el = await estabilizar(f)
    const d = el.querySelector('dialog[open]')!
    expect(texto(d)).toContain('deja de aparecer en el catálogo')
    const confirmar = () => Array.from(d.querySelectorAll('button')).find((b) => texto(b) === 'Dar de baja') as HTMLButtonElement
    expect(confirmar().disabled).toBe(true)
    const area = d.querySelector('textarea') as HTMLTextAreaElement
    area.value = 'Ya no se usa'
    area.dispatchEvent(new Event('input'))
    await estabilizar(f)
    pulsar(d, 'Dar de baja')
    const req = http.expectOne(`${URL}/elem-01/baja`)
    expect(req.request.method).toBe('POST')
    expect(req.request.body).toEqual({ motivo: 'Ya no se usa' })
    req.flush({ codigo: 'AP-CU130-13' }, { status: 409, statusText: 'Conflict' })
    await estabilizar(f)
    expect(texto(d.querySelector('ap-error-de-envio'))).toContain('ya fue dado de baja')
    expect(area.value).toBe('Ya no se usa')
  })
})
