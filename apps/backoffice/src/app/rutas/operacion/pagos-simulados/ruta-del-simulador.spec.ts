import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { Component, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { rutasOperacion } from '../operacion.routes'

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
})
