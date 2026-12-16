import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import type { RespaldoRegistrado } from 'clientes/angular/auditoria'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { filasDeRespaldos, puertoRespaldos, restauracionVencidaDe, tamanoLegible, TOPE_DE_RESPALDOS } from './respaldos'

const GW = 'https://gateway.test/api/v1'
const SHA = 'c3d4c2849201'.padEnd(64, '0')
// Synthetic: the shape of `RespaldoRegistrado` (auditoria.yaml).
const r = (id: string, extra: Partial<RespaldoRegistrado> = {}): RespaldoRegistrado =>
  ({ id, origen: 'despliegue-test', archivo: 'aportaya.dump', tamanoBytes: 4931053, sha256: SHA, resultado: 'EXITOSO', tomadoEn: '2026-12-12T15:00:00Z', ...extra }) as RespaldoRegistrado

describe('respaldos · Sistemas › Respaldos contra GET /plataforma/respaldos', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  })

  it('correcto: tamaño legible, huella corta, resultado y la restauración probada con su instante', () => {
    const [f] = filasDeRespaldos({ items: [r('a', { ultimaRestauracionProbadaEn: '2026-12-12T16:00:00Z' })] })
    expect(f).toMatchObject({ tamano: '4,7 MB', sha256: 'c3d4c2849201', resultado: 'exitoso', ultimaRestauracionProbadaIso: '2026-12-12T16:00:00Z' })
    expect(restauracionVencidaDe(f!, new Date('2026-12-20T00:00:00Z'))).toBe(false)
  })

  it('límite: nunca probada o probada hace más de 30 días está vencida; 0 bytes y 1023 B se leen en bytes', () => {
    const [nunca] = filasDeRespaldos({ items: [r('b', { resultado: 'FALLIDO' as RespaldoRegistrado['resultado'] })] })
    expect(nunca).toMatchObject({ ultimaRestauracionProbadaEl: null, resultado: 'fallido' })
    expect(restauracionVencidaDe(nunca!)).toBe(true)
    const [vieja] = filasDeRespaldos({ items: [r('c', { ultimaRestauracionProbadaEn: '2026-10-01T00:00:00Z' })] })
    expect(restauracionVencidaDe(vieja!, new Date('2026-12-12T00:00:00Z'))).toBe(true)
    expect([tamanoLegible(0), tamanoLegible(1023), tamanoLegible(1024)]).toEqual(['0 B', '1023 B', '1,0 KB'])
  })

  it('inválido: un 503 rechaza el puerto en vez de inventar respaldos', async () => {
    const promesa = TestBed.runInInjectionContext(() => puertoRespaldos()).obtener()
    TestBed.inject(HttpTestingController).expectOne(`${GW}/plataforma/respaldos?limite=${TOPE_DE_RESPALDOS}`).flush(null, { status: 503, statusText: 'No' })
    await expect(promesa).rejects.toBeTruthy()
  })
})
