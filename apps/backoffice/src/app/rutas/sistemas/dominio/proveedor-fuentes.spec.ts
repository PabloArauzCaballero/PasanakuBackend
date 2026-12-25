import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { ES_FUENTE_SIMULADA, provideFuentesDeSistemas } from './proveedor-fuentes'
import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { GATEWAY } from '../../../nucleo/gateway'
import { PUERTO_DESPLIEGUES, PUERTO_RESPALDOS, PUERTO_SERVICIOS } from './puertos'

/**
 * Este archivo es el que se compila en `production` (nunca reemplazado por
 * `fileReplacements`, ver `angular.json`): en los dos modos, sin excepción, nunca entrega
 * datos de ejemplo. Servicios lee su contrato real (auditoria, desde 2026-10-27); despliegues y
 * respaldos también (L6, 2026-12-12, `/plataforma`). `proveedor-fuentes.demo.spec.ts` prueba la otra mitad
 * (H2.S2.M1: "spec del proveedor en los dos modos").
 */
describe('provideFuentesDeSistemas (versión de producción) · nunca datos de ejemplo', () => {
  it('en modo producción: despliegues y respaldos piden a auditoria (L6) y ES_FUENTE_SIMULADA es false', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.test' }, ...provideFuentesDeSistemas('produccion')] })
    expect(TestBed.inject(ES_FUENTE_SIMULADA)).toBe(false)
    const despliegues = TestBed.inject(PUERTO_DESPLIEGUES).obtener()
    const respaldos = TestBed.inject(PUERTO_RESPALDOS).obtener()
    const http = TestBed.inject(HttpTestingController)
    http.expectOne('https://gw.test/plataforma/despliegues?dias=30').flush({ desde: '2026-11-12T00:00:00Z', hasta: '2026-12-12T00:00:00Z', items: [] })
    http.expectOne('https://gw.test/plataforma/respaldos?limite=200').flush({ items: [] })
    await expect(despliegues).resolves.toMatchObject({ despliegues: [], interruptores: [] })
    await expect(respaldos).resolves.toEqual([])
  })

  it('en modo producción: servicios pide la salud real a auditoria, no un simulado', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.test' }, ...provideFuentesDeSistemas('produccion')] })
    const promesa = TestBed.inject(PUERTO_SERVICIOS).obtener()
    TestBed.inject(HttpTestingController).expectOne('https://gw.test/indicadores/operacion/servicios').flush({ consultadoEn: '2026-10-27T16:00:00Z', servicios: [] })
    await expect(promesa).resolves.toEqual([])
  })

  it('incluso pidiendo modo demo, esta versión no tiene simulado: despliegues sigue yendo a la fuente real', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.test' }, ...provideFuentesDeSistemas('demo')] })
    expect(TestBed.inject(ES_FUENTE_SIMULADA)).toBe(false)
    const promesa = TestBed.inject(PUERTO_DESPLIEGUES).obtener()
    TestBed.inject(HttpTestingController).expectOne('https://gw.test/plataforma/despliegues?dias=30').flush(null, { status: 503, statusText: 'No' })
    await expect(promesa).rejects.toBeTruthy()
  })
})
