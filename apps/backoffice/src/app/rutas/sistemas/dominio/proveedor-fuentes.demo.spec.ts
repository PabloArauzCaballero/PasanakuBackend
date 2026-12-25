import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it, vi } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { ES_FUENTE_SIMULADA, provideFuentesDeSistemas } from './proveedor-fuentes.demo'
import { PUERTO_DESPLIEGUES, PUERTO_SERVICIOS } from './puertos'

vi.mock('@aportaya/simulado/backoffice-sistemas', () => ({
  adaptadorSimuladoSistemas: {
    servicios: () => Promise.resolve([{ id: 'x', nombre: 'x', estado: 'operativo', disponibilidad30d: '99.9%', presupuestoErrorRestante: '1%', ultimaInterrupcion: '-' }]),
  },
}))

describe('provideFuentesDeSistemas (versión demo) · elige por modo explícito, no por isDevMode()', () => {
  it('en modo demo: el puerto resuelve con datos y ES_FUENTE_SIMULADA es true', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), ...provideFuentesDeSistemas('demo')] })
    expect(TestBed.inject(ES_FUENTE_SIMULADA)).toBe(true)
    const datos = await TestBed.inject(PUERTO_SERVICIOS).obtener()
    expect(datos).toHaveLength(1)
  })

  it('en modo producción (aunque este archivo tenga el simulado disponible): la fuente real, nunca el simulado', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw.test' }, ...provideFuentesDeSistemas('produccion')] })
    expect(TestBed.inject(ES_FUENTE_SIMULADA)).toBe(false)
    const promesa = TestBed.inject(PUERTO_DESPLIEGUES).obtener()
    TestBed.inject(HttpTestingController).expectOne('https://gw.test/plataforma/despliegues?dias=30').flush({ desde: '2026-11-12T00:00:00Z', hasta: '2026-12-12T00:00:00Z', items: [] })
    await expect(promesa).resolves.toMatchObject({ despliegues: [], interruptores: [] })
  })
})
