import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import type { Incidente } from '../dominio/puertos'
import { DialogoAvanzarEtapa } from './dialogo-avanzar-etapa'

const GW = 'https://gw.test'
const MITIGADO: Incidente = { id: 'i-1', titulo: 'INC-1 · Cobros lentos', severidad: 'sev2', estado: 'abierto', abiertoEl: '-', etapa: 'Mitigado', etapaCodigo: 'MITIGADO' }
type Dlg = { nota: { set(v: string): void }; causaRaiz: { set(v: string): void; (): string }; avanzar(): Promise<void>; abierto(): boolean; valido(): boolean }

function montar(incidente: Incidente) {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(DialogoAvanzarEtapa)
  fixture.componentRef.setInput('incidente', incidente)
  fixture.componentRef.setInput('abierto', true)
  fixture.detectChanges()
  return { fixture, d: fixture.componentInstance as unknown as Dlg, http: TestBed.inject(HttpTestingController) }
}

describe('DialogoAvanzarEtapa (CU-159)', () => {
  it('correcto: de mitigado a post mortem exige causa raíz y envía desde/hacia con ella', async () => {
    const { fixture, d, http } = montar(MITIGADO)
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Pasar a Post mortem')
    d.nota.set('Se agrandó el pool')
    expect(d.valido()).toBe(false)
    d.causaRaiz.set('Pool de conexiones agotado (sintetico)')
    const envio = d.avanzar()
    const req = http.expectOne(`${GW}/plataforma/incidentes/i-1/etapa`)
    expect(req.request.body).toMatchObject({ desde: 'MITIGADO', hacia: 'POST_MORTEM', causaRaiz: 'Pool de conexiones agotado (sintetico)' })
    req.flush({ id: 'i-1', estado: 'POST_MORTEM' })
    await envio
    expect(d.abierto()).toBe(false)
  })

  it('límite: otra persona lo movió (409): queda abierto con lo escrito y lo explica', async () => {
    const { fixture, d, http } = montar(MITIGADO)
    d.nota.set('Se agrandó el pool')
    d.causaRaiz.set('Pool de conexiones agotado (sintetico)')
    const envio = d.avanzar()
    http.expectOne(`${GW}/plataforma/incidentes/i-1/etapa`).flush({ codigo: 'AP-CU159-03', trazaId: 't' }, { status: 409, statusText: 'Conflict' })
    await envio
    fixture.detectChanges()
    expect(d.abierto()).toBe(true)
    expect(d.causaRaiz()).toBe('Pool de conexiones agotado (sintetico)')
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Otra persona movió este incidente')
  })

  it('inválido: el servidor rechaza la causa raíz y el error queda en ese campo; resuelto no ofrece etapa', async () => {
    const { fixture, d, http } = montar(MITIGADO)
    d.nota.set('Se agrandó el pool')
    d.causaRaiz.set('corta pero >10')
    const envio = d.avanzar()
    http.expectOne(`${GW}/plataforma/incidentes/i-1/etapa`).flush({ codigo: 'AP-CU159-02', trazaId: 't' }, { status: 422, statusText: 'x' })
    await envio
    fixture.detectChanges()
    const campo = (fixture.nativeElement as HTMLElement).querySelectorAll('ap-area-de-texto')[1] as HTMLElement
    expect(campo.textContent).toContain('Para pasar a post mortem escribí la causa raíz')
    TestBed.resetTestingModule()
    const resuelto = montar({ ...MITIGADO, etapa: 'Resuelto', etapaCodigo: 'RESUELTO' })
    expect((resuelto.fixture.nativeElement as HTMLElement).querySelector('ap-dialogo')).toBeNull()
  })
})
