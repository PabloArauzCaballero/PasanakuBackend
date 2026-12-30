import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY, GW } from '../../../nucleo/gateway'
import { EnviosFallidos } from './envios-fallidos'

const envio = { servicio: 'aportes', eventoId: 'ev-9', tipo: 'aportes.pago', agotado: true, intentos: 5, ocurridoEn: '2026-12-27T10:00:00Z', motivo: 'El envío falló.' }

describe('EnviosFallidos · CU-191', () => {
  let vista: ComponentFixture<EnviosFallidos>
  let http: HttpTestingController
  const texto = () => (vista.nativeElement as HTMLElement).textContent ?? ''
  const pedir = () => http.expectOne((r) => r.url === `${GW}/plataforma/envios-fallidos`)
  // Sin `whenStable`: espera a los pedidos pendientes, y acá se los contesta después.
  const asentar = async () => {
    await new Promise((r) => setTimeout(r))
    vista.detectChanges()
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
    vista = TestBed.createComponent(EnviosFallidos)
    vista.detectChanges()
    await new Promise((r) => setTimeout(r))
  })

  it('correcto: cada envío con su motivo, y la página siguiente sale desde el último', async () => {
    pedir().flush({ envios: [envio], hayMas: true })
    await asentar()
    expect(texto()).toContain('Sin más intentos por ahora')
    expect((await axe(vista.nativeElement)).violations).toEqual([])
    ;[...(vista.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => b.textContent?.includes('Siguientes'))!.click()
    await asentar()
    const otra = pedir()
    expect([otra.request.params.get('despuesDe'), otra.request.params.get('despuesDeId')]).toEqual([envio.ocurridoEn, 'ev-9'])
  })

  it('límite e inválido: vacío lo dice; si falla, no dice que no hay', async () => {
    pedir().flush({ envios: [], hayMas: false })
    await asentar()
    expect(texto()).toContain('No hay envíos fallidos.')
    ;(vista.componentInstance as unknown as { recurso: { reload(): void } }).recurso.reload()
    await asentar()
    pedir().flush({}, { status: 500, statusText: 'x' })
    await asentar()
    expect(texto()).toContain('Volver a intentar')
    expect(texto()).not.toContain('No hay envíos fallidos.')
  })
})
