import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { ApplicationRef, Component, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router, withComponentInputBinding } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import type { Tablero } from 'clientes/angular/auditoria'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { Armador } from './armador'
import { MisTableros } from './mis-tableros'
import { VerTablero } from './ver-tablero'

const API = 'http://gw/api/v1/indicadores'
const ID = '00000000-0000-4000-8000-000000000240'
const TABLERO = {
  id: ID,
  nombre: 'Mis lunes',
  granularidad: 'MES',
  propio: true,
  tarjetas: [{ codigo: 'SALDO_CARGADO', forma: 'CIFRA', sinPermiso: false }, { codigo: 'TASA_MORA', forma: 'LINEA', sinPermiso: false }],
  areas: [],
  version: 4,
  actualizadoEn: '2026-12-25T12:00:00Z',
} as Tablero
const DISPONIBLES = {
  items: [
    { codigo: 'SALDO_CARGADO', familia: 'FINANZAS', formula: 'Lo cargado', areas: ['FINANCIERO'] },
    { codigo: 'TASA_MORA', familia: 'RIESGO', formula: 'Lo no pagado', areas: ['FINANCIERO'] },
    { codigo: 'GRUPOS_NUEVOS', familia: 'NEGOCIO', formula: 'Los creados', areas: ['FINANCIERO', 'COMERCIAL'] },
  ],
}

@Component({ selector: 'ap-nada', template: '' })
class Nada {}

describe('tableros propios · pantallas', () => {
  let http: HttpTestingController
  let permisos: string[]

  beforeEach(() => {
    permisos = ['TABLERO_FINANCIERO_VER', 'TABLERO_COMPARTIR']
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
        provideRouter(
          [
            { path: 'tablero/mios', component: MisTableros },
            { path: 'tablero/mios/nuevo', component: Armador },
            { path: 'tablero/mios/:id/editar', component: Armador },
            { path: 'tablero/mios/:id', component: VerTablero },
            { path: '**', component: Nada },
          ],
          withComponentInputBinding(),
        ),
      ],
    })
    vi.spyOn(TestBed.inject(Sesion), 'puede').mockImplementation((p) => permisos.includes(p))
    http = TestBed.inject(HttpTestingController)
  })

  async function abrir(ruta: string) {
    const arnes = await RouterTestingHarness.create(ruta)
    TestBed.inject(ApplicationRef).tick()
    const pintar = async () => {
      await new Promise((r) => setTimeout(r))
      TestBed.inject(ApplicationRef).tick()
      arnes.detectChanges()
      return arnes.routeNativeElement as HTMLElement
    }
    return { pintar }
  }
  const boton = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.replace(/\s+/g, ' ').trim() === texto)!
  const pedido = (metodo: string, url: string) => http.expectOne((r) => r.method === metodo && r.url === url)

  it('correcto: arma uno nuevo, lo ordena con botones y lo guarda en ese orden', async () => {
    const { pintar } = await abrir('/tablero/mios/nuevo')
    pedido('GET', `${API}/disponibles`).flush(DISPONIBLES)
    let el = await pintar()
    boton(el, 'Agregar Saldo cargado').click()
    el = await pintar()
    boton(el, 'Agregar Tasa de mora').click()
    el = await pintar()
    expect(boton(el, 'Agregar Tasa de mora')).toBeUndefined()
    boton(el, 'Subir Tasa de mora').click()
    el = await pintar()
    expect(el.querySelector('.oculto[role=status]')?.textContent).toBe('Tasa de mora: lugar 1 de 2')
    const nombre = el.querySelector<HTMLInputElement>('ap-campo input')!
    nombre.value = '  Mis lunes '
    nombre.dispatchEvent(new Event('input'))
    el = await pintar()
    boton(el, 'Guardar el tablero').click()
    el = await pintar()
    const req = pedido('POST', `${API}/tableros`)
    expect(req.request.body).toEqual({ nombre: 'Mis lunes', granularidad: 'MES', tarjetas: [{ codigo: 'TASA_MORA', forma: 'LINEA' }, { codigo: 'SALDO_CARGADO', forma: 'LINEA' }] })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()

    // Falla: lo armado queda y se puede volver a intentar con la misma clave.
    req.flush({ codigo: 'AP-GW-503' }, { status: 503, statusText: 'x' })
    el = await pintar()
    expect(el.querySelectorAll('ap-lista-de-elegidos li')).toHaveLength(2)
    boton(el, 'Guardar el tablero').click()
    await pintar()
    const otra = pedido('POST', `${API}/tableros`)
    expect(otra.request.headers.get('Idempotency-Key')).toBe(req.request.headers.get('Idempotency-Key'))
  })

  it('inválido: sin nombre ni indicadores no pide nada y dice qué falta en cada lugar', async () => {
    const { pintar } = await abrir('/tablero/mios/nuevo')
    pedido('GET', `${API}/disponibles`).flush(DISPONIBLES)
    boton(await pintar(), 'Guardar el tablero').click()
    const el = await pintar()
    http.expectNone((r) => r.method === 'POST')
    expect(el.textContent).toContain('Ponele un nombre al tablero.')
    expect(document.activeElement).toBe(el.querySelector('ap-campo input'))
    expect(el.textContent).toContain('Agregá al menos un indicador.')
  })

  it('límite: otro lo cambió antes; lo dice y no pierde lo armado', async () => {
    const { pintar } = await abrir(`/tablero/mios/${ID}/editar`)
    pedido('GET', `${API}/disponibles`).flush(DISPONIBLES)
    pedido('GET', `${API}/tableros/${ID}`).flush(TABLERO)
    let el = await pintar()
    boton(el, 'Quitar Tasa de mora').click()
    el = await pintar()
    boton(el, 'Guardar el tablero').click()
    await pintar()
    const req = pedido('PUT', `${API}/tableros/${ID}`)
    expect(req.request.body.version).toBe(4)
    req.flush({ codigo: 'AP-CU240-03' }, { status: 409, statusText: 'x' })
    el = await pintar()
    expect(el.textContent).toContain('cambió después de que lo abriste')
    expect(el.querySelectorAll('ap-lista-de-elegidos li')).toHaveLength(1)
  })

  it('vacío y error de la lista: el vacío orienta y el error deja reintentar sin mostrar el detalle interno', async () => {
    const { pintar } = await abrir('/tablero/mios')
    pedido('GET', `${API}/tableros`).flush({ items: [], pagina: 1, limite: 20, total: 0 })
    expect((await pintar()).textContent).toContain('Todavía no armaste ningún tablero')

    await TestBed.inject(Router).navigateByUrl('/otra')
    await TestBed.inject(Router).navigateByUrl('/tablero/mios')
    TestBed.inject(ApplicationRef).tick()
    pedido('GET', `${API}/tableros`).flush({ mensaje: 'SQL interno' }, { status: 500, statusText: 'x' })
    const el = await pintar()
    expect(el.textContent).not.toContain('SQL interno')
    expect(boton(el, 'Volver a intentar')).toBeTruthy()
  })

  it('correcto: antes de compartir dice qué no ve cada área, y esa no se puede marcar', async () => {
    const { pintar } = await abrir(`/tablero/mios/${ID}`)
    pedido('GET', `${API}/tableros/${ID}`).flush(TABLERO)
    await pintar()
    pedido('GET', `${API}/disponibles`).flush(DISPONIBLES)
    let el = await pintar()
    const area = (a: string) => el.querySelector<HTMLElement>(`[data-area=${a}]`)!
    expect(area('FINANCIERO').textContent).toContain('Ve todos los indicadores.')
    expect(area('COMERCIAL').textContent).toContain('No ve ninguno')
    expect(area('COMERCIAL').querySelector('input')!.disabled).toBe(true)

    area('FINANCIERO').querySelector('input')!.click()
    el = await pintar()
    boton(el, 'Guardar').click()
    await pintar()
    expect(pedido('PUT', `${API}/tableros/${ID}/areas`).request.body).toEqual({ areas: ['FINANCIERO'], version: 4 })
  })

  it('correcto: a un área que no ve todo se le hace una copia sin esas tarjetas, sin compartirla sola', async () => {
    const { pintar } = await abrir(`/tablero/mios/${ID}`)
    const conTres = { ...TABLERO, tarjetas: [...TABLERO.tarjetas, { codigo: 'GRUPOS_NUEVOS', forma: 'BARRAS', sinPermiso: false }] }
    pedido('GET', `${API}/tableros/${ID}`).flush(conTres)
    await pintar()
    pedido('GET', `${API}/disponibles`).flush(DISPONIBLES)
    const el = await pintar()
    expect(el.querySelector('[data-area=SISTEMAS]')!.textContent).toContain('No ve ninguno')
    el.querySelector<HTMLElement>('[data-area=COMERCIAL] button')!.click()
    await pintar()
    const req = pedido('POST', `${API}/tableros`)
    expect(req.request.body).toEqual({ nombre: 'Mis lunes · Área comercial', granularidad: 'MES', tarjetas: [{ codigo: 'GRUPOS_NUEVOS', forma: 'BARRAS' }] })
    req.flush({ ...conTres, id: 'copia', ...req.request.body, version: 1 })
    await pintar()
    expect(TestBed.inject(Router).url).toBe('/tablero/mios/copia')
    http.expectNone((r) => r.url.endsWith('/areas'))
  })

  it('límite: uno compartido se copia y no se cambia; hacerse cargo pide el permiso', async () => {
    permisos = ['TABLERO_FINANCIERO_VER']
    const { pintar } = await abrir(`/tablero/mios/${ID}`)
    pedido('GET', `${API}/tableros/${ID}`).flush({ ...TABLERO, propio: false, areas: ['FINANCIERO'] })
    const el = await pintar()
    expect([el.textContent!.includes('Lo administra otra persona'), !!boton(el, 'Hacer una copia')]).toEqual([true, true])
    for (const no of ['Cambiar', 'Compartir', 'Hacerme cargo']) expect(boton(el, no), no).toBeUndefined()
  })
})
