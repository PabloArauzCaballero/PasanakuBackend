import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { Component, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router, type CanMatchFn } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { rutasOperacion } from '../operacion.routes'
import { SimuladorDePagos } from './dominio/simulador-de-pagos'

/**
 * R18-01 · EJEC-18c · la RUTA directa `/operacion/pagos-simulados` también depende del servidor: la guarda sondea la
 * consulta existente `listarPagosSimuladosDelGrupo` (200 solo en perfil local/test). En producción (404) la ruta lleva a
 * «no encontrado», sin el rótulo de prueba. Prueba de UI contra HTTP simulado; datos sintéticos.
 */
const GW = 'http://gw/api/v1'
const ID = 'c9900000-0000-4000-8000-000000000002'

@Component({ template: 'tablero' })
class Tablero {}

describe('R18-01 · ruta directa al simulador · [UI contra HTTP simulado]', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([{ path: 'operacion', children: rutasOperacion }, { path: 'tablero', component: Tablero }]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: GW },
      ],
    })
    http = TestBed.inject(HttpTestingController)
  })

  async function navegar(url: string, sonda?: { estado: number; cuerpo: object; url: string }) {
    const h = await RouterTestingHarness.create()
    const ida = h.navigateByUrl(url)
    if (sonda) {
      await new Promise((r) => setTimeout(r))
      http.expectOne(sonda.url).flush(sonda.cuerpo, { status: sonda.estado, statusText: 'x' })
    }
    await ida
    h.detectChanges()
    return h.routeNativeElement?.textContent ?? ''
  }

  it('producción (404): la ruta lleva a «no encontrado», sin rótulo de prueba', async () => {
    TestBed.inject(Sesion).abrir('t', ['ADMIN_PLATAFORMA'], 'r')
    const texto = await navegar(`/operacion/pagos-simulados?grupo=${ID}`, { estado: 404, cuerpo: {}, url: `${GW}/qr/simulador/grupos/${ID}/pagos` })
    expect(texto).toContain('No encontramos esta página')
    expect(texto).not.toContain('Entorno de prueba')
    expect(texto).not.toContain('simulad')
  })

  it('producción sin grupo en la URL: sondea con el UUID nulo y también lleva a «no encontrado»', async () => {
    TestBed.inject(Sesion).abrir('t', ['ADMIN_PLATAFORMA'], 'r')
    const nulo = '00000000-0000-0000-0000-000000000000'
    const texto = await navegar('/operacion/pagos-simulados', { estado: 404, cuerpo: {}, url: `${GW}/qr/simulador/grupos/${nulo}/pagos` })
    expect(texto).toContain('No encontramos esta página')
  })

  it('TEST (200): la ruta monta la pantalla del simulador', async () => {
    TestBed.inject(Sesion).abrir('t', ['ADMIN_PLATAFORMA'], 'r')
    const texto = await navegar(`/operacion/pagos-simulados?grupo=${ID}`, { estado: 200, cuerpo: { items: [] }, url: `${GW}/qr/simulador/grupos/${ID}/pagos` })
    expect(texto).toContain('Entorno de prueba')
    expect(texto).not.toContain('No encontramos esta página')
  })

  it('sin ADMIN_PLATAFORMA: al tablero, sin preguntar al simulador', async () => {
    TestBed.inject(Sesion).abrir('t', ['RECLAMO_VER'], 'r')
    await navegar(`/operacion/pagos-simulados?grupo=${ID}`)
    expect(TestBed.inject(Router).url).toBe('/tablero')
    http.expectNone((r) => r.url.includes('/qr/simulador/'))
  })

  /** Contesta cada sonda que salió y devuelve qué se preguntó. */
  async function conSondas(permisos: string[], estados: Record<string, number>) {
    TestBed.inject(Sesion).abrir('t', permisos, 'r')
    const h = await RouterTestingHarness.create()
    const ida = h.navigateByUrl('/operacion/pagos-simulados')
    await new Promise((r) => setTimeout(r))
    const sondas = http.match((r) => /simulador|pagos-de-prueba/.test(r.url))
    for (const s of sondas) {
      const estado = estados[s.request.url.split('/').at(-1)!]!
      s.flush(estado === 200 ? { items: [] } : {}, { status: estado, statusText: 'x' })
    }
    await ida
    h.detectChanges()
    return { texto: h.routeNativeElement?.textContent ?? '', sondas: sondas.map((s) => s.request.url.replace(GW, '')) }
  }

  it('Tesorería: solo pregunta por retiros y solo ve retiros', async () => {
    const { texto, sondas } = await conSondas(['ver:operacion', 'ENTREGA_EJECUTAR'], { retiros: 200 })
    expect(sondas).toEqual(['/pagos-de-prueba/operacion/retiros'])
    expect(texto).toContain('Entorno de prueba')
    expect(TestBed.inject(Sesion).simulables()).toEqual(['retiros'])
    http.expectNone((r) => r.url.includes('/grupos'))
  })

  it('las tres partes: aparecen las que el servidor tiene; la que contesta 404 no se ofrece', async () => {
    const { texto } = await conSondas(['ADMIN_PLATAFORMA', 'RECARGA_ACREDITAR', 'ENTREGA_EJECUTAR'], { pagos: 200, recargas: 404, retiros: 200 })
    expect(texto).toContain('Cuotas')
    expect(texto).toContain('Retiros')
    expect(texto).not.toContain('Recargas')
  })

  it.each([404, 403, 500])('producción: todas las listas en %i ⇒ «no encontrado» y el menú sigue sin simulador', async (estado) => {
    const { texto } = await conSondas(['ADMIN_PLATAFORMA', 'RECARGA_ACREDITAR', 'ENTREGA_EJECUTAR'], { pagos: estado, recargas: estado, retiros: estado })
    expect(texto).toContain('No encontramos esta página')
    expect(TestBed.inject(Sesion).haySimulador()).toBe(false)
  })

  it('si el token se renueva mientras se pregunta, la respuesta vale igual', () => {
    const sesion = TestBed.inject(Sesion)
    sesion.abrir('t1', ['ENTREGA_EJECUTAR'], 'r', 'persona')
    TestBed.inject(SimuladorDePagos).consultar().subscribe()
    sesion.abrir('t2', ['ENTREGA_EJECUTAR'], 'r', 'persona')
    http.expectOne((r) => r.url.endsWith('/retiros')).flush({ items: [] })
    expect(sesion.haySimulador()).toBe(true)
  })

  it('la precarga en reposo corre la guarda sin navegar: no pregunta nada al servidor', () => {
    TestBed.inject(Sesion).abrir('t', ['ENTREGA_EJECUTAR'], 'r')
    const guarda = rutasOperacion.find((r) => r.path === 'pagos-simulados')!.canMatch![1] as CanMatchFn
    expect(TestBed.runInInjectionContext(() => guarda({}, [], {} as never))).toBe(false)
    http.expectNone(() => true)
  })

  it.each([[true, ['cuotas']], [false, []]])('al entrar pregunta una sola vez, a la operación que contesta 200 en todos lados: disponible=%s', (disponible, esperado) => {
    const sesion = TestBed.inject(Sesion)
    TestBed.runInInjectionContext(() => TestBed.inject(SimuladorDePagos).vigilar())
    sesion.abrir('t', ['RECARGA_ACREDITAR', 'ENTREGA_EJECUTAR'], 'r', 'tesoreria')
    TestBed.tick()
    http.expectNone(() => true)
    sesion.abrir('t', ['ADMIN_PLATAFORMA', 'RECARGA_VER', 'RECARGA_ACREDITAR'], 'r', 'plataforma')
    TestBed.tick()
    http.expectOne(`${GW}/aportes/simulador-de-pagos`).flush({ disponible })
    expect(sesion.simulables()).toEqual(esperado)
    http.expectNone(() => true)
  })

  it('si la sesión se cerró mientras se preguntaba, la respuesta no le abre el simulador a la siguiente', async () => {
    const sesion = TestBed.inject(Sesion)
    sesion.abrir('t', ['ENTREGA_EJECUTAR'], 'r')
    TestBed.inject(SimuladorDePagos).consultar().subscribe()
    sesion.cerrar()
    http.expectOne((r) => r.url.endsWith('/retiros')).flush({ items: [] })
    expect(sesion.haySimulador()).toBe(false)
  })
})
