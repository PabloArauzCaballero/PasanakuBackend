import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import type { DespliegueRegistrado, HistorialDeDespliegues } from 'clientes/angular/auditoria'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { DIAS_DE_HISTORIAL, filasDeDespliegues, puertoDespliegues } from './despliegues'

const GW = 'https://gateway.test/api/v1'
const URL = `${GW}/plataforma/despliegues?dias=${DIAS_DE_HISTORIAL}`

// Synthetic: the shape of `DespliegueRegistrado` (auditoria.yaml).
const d = (id: string, resultado: string, sha?: string): DespliegueRegistrado =>
  ({ id, servicio: 'aportes', sha, entorno: 'test', terminadoEn: '2026-12-12T15:00:00Z', resultado, desplegadoPor: 'autodespliegue', origen: 'AUTODESPLIEGUE' }) as DespliegueRegistrado
const historial = (items: DespliegueRegistrado[]): HistorialDeDespliegues => ({ desde: '2026-11-12T15:00:00Z', hasta: '2026-12-12T15:00:00Z', items })

describe('despliegues · Sistemas › Despliegues contra GET /plataforma/despliegues', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  })

  it('correcto: resultado en palabras, sha corto como versión, instante ISO y ventana; nunca interruptores', () => {
    const r = filasDeDespliegues(historial([d('a', 'EXITOSO', '0123456789abcdef'), d('b', 'FALLIDO', 'abcdef1'), d('c', 'CANCELADO', 'abcdef2')]))
    expect(r.despliegues.map((f) => [f.estado, f.version])).toEqual([['exitoso', '0123456'], ['fallido', 'abcdef1'], ['cancelado', 'abcdef2']])
    expect(r.despliegues[0]).toMatchObject({ servicio: 'aportes', desplegadoPor: 'autodespliegue', terminadoIso: '2026-12-12T15:00:00Z' })
    expect(r.interruptores).toEqual([])
    expect(r.ventana).toEqual({ desdeIso: '2026-11-12T15:00:00Z', hastaIso: '2026-12-12T15:00:00Z' })
  })

  it('límite: sin despliegues, ninguna fila; sin sha, la versión es «—»; un resultado nuevo se lee como fallido', () => {
    expect(filasDeDespliegues(historial([])).despliegues).toEqual([])
    const [sinSha, nuevo] = filasDeDespliegues(historial([d('a', 'EXITOSO'), d('b', 'REVERTIDO_PARCIAL', 'abc1234')])).despliegues
    expect(sinSha?.version).toBe('—')
    expect(nuevo?.estado).toBe('fallido')
  })

  it('correcto: el puerto pide la ventana de 30 días y entrega las filas', async () => {
    const promesa = TestBed.runInInjectionContext(() => puertoDespliegues()).obtener()
    TestBed.inject(HttpTestingController).expectOne(URL).flush(historial([d('a', 'EXITOSO', 'abc1234')]))
    await expect(promesa).resolves.toMatchObject({ despliegues: [{ id: 'a', estado: 'exitoso' }] })
  })

  it('inválido: un 500 del servidor rechaza el puerto (la pantalla muestra el error, no datos)', async () => {
    const promesa = TestBed.runInInjectionContext(() => puertoDespliegues()).obtener()
    TestBed.inject(HttpTestingController).expectOne(URL).flush({ codigo: 'AP-X' }, { status: 500, statusText: 'Error' })
    await expect(promesa).rejects.toBeTruthy()
  })
})
