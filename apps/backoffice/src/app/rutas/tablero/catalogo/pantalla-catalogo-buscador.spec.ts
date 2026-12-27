import { Location } from '@angular/common'
import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { ChangeDetectionStrategy, Component, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { Router, provideRouter } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { OBLIGACION, paginaDe, resumen } from './catalogo-sintetico'
import { PantallaCatalogo } from './pantalla-catalogo'

const BASE = 'http://gw/api/v1/indicadores/catalogo-de-datos'
const LISTA = '/tablero/catalogo-de-datos'
const FICHA = `${LISTA}/aportes/obligacion_aporte`

@Component({ selector: 'ap-ficha-de-prueba', template: 'ficha', changeDetection: ChangeDetectionStrategy.OnPush })
class Ficha {}

/** Condición 176: buscar y tocar una fila antes de que se aplique la búsqueda, la primera vez que se baja la ficha. */
describe('PantallaCatalogo · buscar y tocar una fila enseguida', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  it('correcto: abre la ficha aunque tarde en bajar, y al volver atrás la búsqueda está aplicada', async () => {
    let bajada!: () => void
    const descarga = new Promise<void>((listo) => (bajada = listo))
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([
          { path: 'tablero/catalogo-de-datos', component: PantallaCatalogo },
          { path: 'tablero/catalogo-de-datos/:esquema/:tabla', loadComponent: () => descarga.then(() => Ficha) },
        ]),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
      ],
    })
    const arnes = await RouterTestingHarness.create(LISTA)
    const router = TestBed.inject(Router)
    router.setUpLocationChangeListener()
    const http = TestBed.inject(HttpTestingController)
    http.expectOne(`${BASE}/resumen`).flush(resumen())
    http.expectOne(`${BASE}/tablas?pagina=1&limite=20`).flush(paginaDe([OBLIGACION]))
    await vi.advanceTimersByTimeAsync(0)
    arnes.detectChanges()

    const pantalla = arnes.routeNativeElement!
    const buscador = pantalla.querySelector<HTMLInputElement>('input[type="search"]')!
    buscador.value = 'obligación'
    buscador.dispatchEvent(new Event('input'))
    pantalla.querySelector<HTMLAnchorElement>(`a[href="${FICHA}"]`)!.click()
    await vi.advanceTimersByTimeAsync(2000)
    bajada()
    await vi.advanceTimersByTimeAsync(0)
    expect(router.url).toBe(FICHA)

    TestBed.inject(Location).back()
    await vi.advanceTimersByTimeAsync(500)
    expect(router.parseUrl(router.url).queryParams).toEqual({ q: 'obligación' })
  })
})
