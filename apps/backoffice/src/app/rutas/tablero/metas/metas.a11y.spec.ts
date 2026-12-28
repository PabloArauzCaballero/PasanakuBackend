import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { ApplicationRef, provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { axe } from 'vitest-axe'
import { describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { MetasYAvisos } from './metas-y-avisos'

const API = 'http://gw/api/v1/indicadores'

describe('metas y avisos · accesibilidad', () => {
  it('sin violaciones con formularios, una meta por aprobar y un aviso que cruzó', async () => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
    })
    vi.spyOn(TestBed.inject(Sesion), 'puede').mockReturnValue(true)
    const http = TestBed.inject(HttpTestingController)
    const fixture = TestBed.createComponent(MetasYAvisos)
    const pintar = async () => {
      await new Promise((r) => setTimeout(r))
      TestBed.inject(ApplicationRef).tick()
      fixture.detectChanges()
    }
    const responder = (url: string, cuerpo: Record<string, unknown>) => http.expectOne((r) => r.url === url).flush(cuerpo)
    await pintar()
    responder(`${API}/disponibles`, { items: [{ codigo: 'TASA_MORA', familia: 'RIESGO', formula: 'Lo no pagado', areas: ['FINANCIERO'] }] })
    await pintar()
    responder(`${API}/metas`, { items: [{ id: 'm1', codigo: 'TASA_MORA', unidad: 'PORCENTAJE', periodo: '2027-01', valor: '5', aprobada: false, propia: false, version: 1, propuestaEn: '2026-12-01T12:00:00Z' }], pagina: 1, limite: 20, total: 1 })
    responder(`${API}/avisos`, { items: [{ codigo: 'TASA_MORA', unidad: 'PORCENTAJE', sentido: 'SOBRE', umbral: '10', activo: false, ultimoAvisoDia: '2026-12-01', ultimoAvisoPeriodo: '2026-11' }], pagina: 1, limite: 20, total: 1 })
    await pintar()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
