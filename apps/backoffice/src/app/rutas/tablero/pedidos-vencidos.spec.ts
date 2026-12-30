import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../nucleo/gateway'
import { Sesion } from '../../nucleo/sesion'
import { Tablero } from './tablero'

const GW = 'http://gw/api/v1'
const URL = `${GW}/uif/requerimientos/vencidos`

function montar(permisos: string[]) {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: GATEWAY, useValue: GW }],
  })
  TestBed.inject(Sesion).abrir('t', permisos, 'BACKOFFICE', 'op-1')
  const fixture = TestBed.createComponent(Tablero)
  fixture.detectChanges()
  return { fixture, http: TestBed.inject(HttpTestingController), raiz: fixture.nativeElement as HTMLElement }
}

async function estabilizar(fixture: { whenStable: () => Promise<unknown>; detectChanges: () => void }) {
  await new Promise<void>((resolver) => queueMicrotask(resolver))
  await fixture.whenStable()
  fixture.detectChanges()
}

const indicador = (raiz: HTMLElement) => raiz.querySelector<HTMLElement>('ap-pedidos-vencidos')

describe('Tablero · pedidos de autoridad vencidos', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify())

  it('correcto: Cumplimiento ve cargando y después la cantidad, con el camino a la lista', async () => {
    const { fixture, http, raiz } = montar(['REQUERIMIENTO_AUTORIDAD_VER'])
    expect(indicador(raiz)!.textContent).toContain('Contando')
    http.expectOne(URL).flush({ cantidad: 2 })
    await estabilizar(fixture)
    expect(indicador(raiz)!.querySelector('strong')?.textContent).toBe('2')
    expect(indicador(raiz)!.querySelector('a')?.getAttribute('href')).toBe('/cumplimiento/uif/requerimientos')
  })

  it('límite: en cero lo dice y no ofrece la lista', async () => {
    const { fixture, http, raiz } = montar(['REQUERIMIENTO_AUTORIDAD_VER'])
    http.expectOne(URL).flush({ cantidad: 0 })
    await estabilizar(fixture)
    expect(indicador(raiz)!.textContent).toContain('No hay pedidos vencidos')
    expect(indicador(raiz)!.querySelector('a')).toBeNull()
  })

  it('inválido: si falla no muestra un cero, y deja reintentar', async () => {
    const { fixture, http, raiz } = montar(['REQUERIMIENTO_AUTORIDAD_VER'])
    http.expectOne(URL).flush({}, { status: 500, statusText: 'Error' })
    await estabilizar(fixture)
    expect(indicador(raiz)!.querySelector('[role="alert"]')).toBeTruthy()
    expect(indicador(raiz)!.textContent).not.toContain('No hay pedidos vencidos')
  })

  it('inválido: sin el permiso el indicador no existe y no se pide nada', async () => {
    const { fixture, raiz } = montar(['TABLERO_CUMPLIMIENTO_VER', 'CUMPLIMIENTO_REPORTAR'])
    await estabilizar(fixture)
    expect(indicador(raiz)).toBeNull()
    expect(raiz.textContent).not.toContain('Pedidos de autoridad vencidos')
  })
})
