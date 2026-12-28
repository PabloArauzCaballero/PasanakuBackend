import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { ApplicationRef, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../nucleo/gateway'
import { erroresInterceptor } from '../../nucleo/errores.interceptor'
import { trazaInterceptor } from '../../nucleo/traza.interceptor'
import { TableroDeArea } from './tablero-de-area'

const BASE = 'http://gw/api/v1/indicadores'

const DISPONIBLES = {
  items: [
    { codigo: 'RECLAMOS_ABIERTOS', familia: 'OPERACION', areas: ['SOPORTE'], formula: 'f' },
    { codigo: 'SALDO_CARGADO', familia: 'FINANZAS', areas: ['FINANCIERO'], formula: 'f' },
  ],
}

describe('TableroDeArea', () => {
  let http: HttpTestingController

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(withInterceptors([trazaInterceptor, erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
        provideRouter([]),
      ],
    })
    http = TestBed.inject(HttpTestingController)
  })

  async function montar() {
    const fixture = TestBed.createComponent(TableroDeArea)
    fixture.componentRef.setInput('area', 'soporte')
    fixture.detectChanges()
    TestBed.inject(ApplicationRef).tick()
    return fixture
  }

  async function responder() {
    http.expectOne((r) => r.url === `${BASE}/disponibles`).flush(DISPONIBLES)
    http.expectOne((r) => r.url === BASE).flush({ periodo: '2026-09', provisorio: false, dimension: 'GLOBAL', indicadores: [] })
    await TestBed.inject(ApplicationRef).whenStable()
  }

  it('muestra solo los indicadores de su área, y el que no llegó como «sin datos», no como cero', async () => {
    const fixture = await montar()
    await responder()
    fixture.detectChanges()
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? ''
    expect(texto).toContain('Reclamos abiertos')
    expect(texto).not.toContain('Saldo cargado')
    expect(texto).toContain('Sin datos en el período')
  })

  it('pide el archivo del período que se está mirando y no deja pedirlo dos veces a la vez', async () => {
    const crear = vi.fn(() => 'blob:x')
    Object.assign(URL, { createObjectURL: crear, revokeObjectURL: vi.fn() })
    const fixture = await montar()
    await responder()
    fixture.detectChanges()
    const csv = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => b.textContent?.includes('CSV'))!
    csv.click()
    csv.click()
    const pedido = http.expectOne((r) => r.url === `${BASE}/archivo`)
    expect(pedido.request.params.get('formato')).toBe('CSV')
    expect(pedido.request.params.get('periodo')).toMatch(/^\d{4}-\d{2}$/)
    pedido.flush(new Blob(['a']))
    await TestBed.inject(ApplicationRef).whenStable()
    expect(crear).toHaveBeenCalledOnce()
  })
})
