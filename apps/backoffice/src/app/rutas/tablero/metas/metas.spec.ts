import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { ApplicationRef, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { MetasYAvisos } from './metas-y-avisos'

const API = 'http://gw/api/v1/indicadores'
const DISPONIBLES = { items: [{ codigo: 'TASA_MORA', familia: 'RIESGO', formula: 'Lo no pagado', areas: ['FINANCIERO'] }] }
const META = { id: 'm1', codigo: 'TASA_MORA', unidad: 'PORCENTAJE', periodo: '2027-01', valor: '5', aprobada: false, propia: false, version: 2, propuestaEn: '2026-12-01T12:00:00Z' }
const pagina = (items: unknown[]) => ({ items, pagina: 1, limite: 20, total: items.length })

describe('metas y avisos · pantalla', () => {
  let http: HttpTestingController
  let permisos: string[]

  beforeEach(() => {
    permisos = ['TABLERO_RIESGOS_VER']
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
        provideRouter([]),
      ],
    })
    vi.spyOn(TestBed.inject(Sesion), 'puede').mockImplementation((p) => permisos.includes(p))
    http = TestBed.inject(HttpTestingController)
  })

  async function abrir() {
    const fixture = TestBed.createComponent(MetasYAvisos)
    const pintar = async () => {
      await new Promise((r) => setTimeout(r))
      TestBed.inject(ApplicationRef).tick()
      fixture.detectChanges()
      return fixture.nativeElement as HTMLElement
    }
    await pintar()
    pedido('GET', `${API}/disponibles`).flush(DISPONIBLES)
    await pintar()
    return { pintar }
  }
  const boton = (el: ParentNode, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s+/g, ' ').trim() === texto)!
  const pedido = (metodo: string, url: string) => http.expectOne((r) => r.method === metodo && r.url === url)

  function escribir(el: HTMLElement, etiqueta: string, valor: string, dentroDe = 'ap-avisos-de-umbral') {
    const raiz = el.querySelector(dentroDe)!
    const id = [...raiz.querySelectorAll('label')].find((l) => l.textContent!.trim() === etiqueta)!.getAttribute('for')!
    const control = raiz.querySelector<HTMLInputElement | HTMLSelectElement>(`#${id}`)!
    control.value = valor
    control.dispatchEvent(new Event(control instanceof HTMLSelectElement ? 'change' : 'input'))
  }

  it('vacío: dice por qué no hay nada y quien no propone no ve el formulario', async () => {
    const { pintar } = await abrir()
    pedido('GET', `${API}/metas`).flush(pagina([]))
    pedido('GET', `${API}/avisos`).flush(pagina([]))
    const el = await pintar()
    expect(el.textContent).toContain('Todavía no hay metas')
    expect(el.textContent).toContain('No configuraste ningún aviso')
    expect(boton(el, 'Proponer meta')).toBeUndefined()
  })

  it('inválido: sin datos no pide nada y marca cada campo', async () => {
    permisos = ['TABLERO_RIESGOS_VER', 'TABLERO_COMPARTIR']
    const { pintar } = await abrir()
    pedido('GET', `${API}/metas`).flush(pagina([]))
    pedido('GET', `${API}/avisos`).flush(pagina([]))
    boton(await pintar(), 'Proponer meta').click()
    boton(await pintar(), 'Guardar aviso').click()
    const el = await pintar()
    http.expectNone((r) => r.method !== 'GET')
    expect(el.textContent).toContain('Elegí un indicador.')
    expect(el.textContent).toContain('Escribí un período')
  })

  it('correcto: guarda el umbral con la coma como decimal y muestra cuándo cruzó', async () => {
    const { pintar } = await abrir()
    pedido('GET', `${API}/metas`).flush(pagina([]))
    pedido('GET', `${API}/avisos`).flush(pagina([{ codigo: 'TASA_MORA', unidad: 'PORCENTAJE', sentido: 'SOBRE', umbral: '10', activo: true, ultimoAvisoDia: '2026-12-01', ultimoAvisoPeriodo: '2026-11' }]))
    let el = await pintar()
    expect(el.textContent).toContain('te avisamos el 2026-12-01 por el valor de 2026-11')
    escribir(el, 'Indicador', 'TASA_MORA')
    escribir(el, 'Umbral', '7,5')
    escribir(el, 'Unidad', 'PORCENTAJE')
    el = await pintar()
    boton(el, 'Guardar aviso').click()
    await pintar()
    const req = pedido('PUT', `${API}/avisos/TASA_MORA`)
    expect(req.request.body).toEqual({ unidad: 'PORCENTAJE', sentido: 'SOBRE', umbral: '7.5', activo: true })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
  })

  it('límite: aprueba con confirmación y, si la propuesta cambió, lo dice y vuelve a pedir la lista', async () => {
    permisos = ['TABLERO_RIESGOS_VER', 'TABLERO_META_APROBAR']
    const { pintar } = await abrir()
    pedido('GET', `${API}/metas`).flush(pagina([META, { ...META, id: 'm2', propia: true }]))
    pedido('GET', `${API}/avisos`).flush(pagina([]))
    let el = await pintar()
    expect(el.querySelector('[data-meta=m2]')!.textContent).toContain('la aprueba otra persona')
    boton(el.querySelector('[data-meta=m1]')!, 'Aprobar').click()
    el = await pintar()
    http.expectNone((r) => r.method === 'POST')
    boton(el.querySelector('ap-dialogo')!, 'Aprobar').click()
    await pintar()
    const req = pedido('POST', `${API}/metas/m1/aprobacion`)
    expect(req.request.body).toEqual({ version: 2 })
    req.flush({ codigo: 'AP-CU98-13' }, { status: 409, statusText: 'x' })
    el = await pintar()
    expect(el.textContent).toContain('La propuesta cambió')
    pedido('GET', `${API}/metas`).flush(pagina([META]))
  })

  it('error: la lista falla y deja reintentar sin el detalle interno', async () => {
    const { pintar } = await abrir()
    pedido('GET', `${API}/metas`).flush({ mensaje: 'SQL interno' }, { status: 500, statusText: 'x' })
    pedido('GET', `${API}/avisos`).flush(pagina([]))
    const el = await pintar()
    expect(el.textContent).not.toContain('SQL interno')
    expect(boton(el, 'Volver a intentar')).toBeTruthy()
  })
})
