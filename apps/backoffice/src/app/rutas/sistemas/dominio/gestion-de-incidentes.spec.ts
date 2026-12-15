import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { etapaSiguiente, gestionDeIncidentes, rechazoDe } from './gestion-de-incidentes'

const GW = 'https://gateway.test/api/v1'
const DECLARAR = { titulo: 'Cobros lentos', severidad: 'SEV2', sistemaAfectado: 'aportes', descripcion: 'Latencia alta sintetica', impactoUsuarios: 3 } as const

describe('gestión de incidentes (CU-159) · POST /plataforma/incidentes y /etapa', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  })

  it('correcto: declarar envía el cuerpo del contrato con Idempotency-Key UUID', async () => {
    const g = TestBed.runInInjectionContext(() => gestionDeIncidentes())
    const promesa = g.declarar(DECLARAR as never)
    const req = TestBed.inject(HttpTestingController).expectOne(`${GW}/plataforma/incidentes`)
    expect(req.request.method).toBe('POST')
    expect(req.request.body).toEqual(DECLARAR)
    expect(req.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    req.flush({ id: 'i-1', estado: 'DETECTADO' })
    await expect(promesa).resolves.toMatchObject({ id: 'i-1' })
  })

  it('correcto: avanzar va a /etapa con desde y hacia; la etapa siguiente es de a una y resuelto no tiene', async () => {
    const g = TestBed.runInInjectionContext(() => gestionDeIncidentes())
    const promesa = g.avanzar('i-1', { desde: 'DETECTADO', hacia: 'MITIGADO', nota: 'reinicio' } as never)
    const req = TestBed.inject(HttpTestingController).expectOne(`${GW}/plataforma/incidentes/i-1/etapa`)
    expect(req.request.body).toMatchObject({ desde: 'DETECTADO', hacia: 'MITIGADO' })
    req.flush({ id: 'i-1', estado: 'MITIGADO' })
    await promesa
    expect([etapaSiguiente('DETECTADO'), etapaSiguiente('POST_MORTEM'), etapaSiguiente('RESUELTO'), etapaSiguiente(undefined)]).toEqual(['MITIGADO', 'RESUELTO', null, null])
  })

  it('inválido: la causa raíz faltante va a su campo; la carrera y el resto quedan generales, nunca el error crudo', () => {
    expect(rechazoDe({ codigo: 'AP-CU159-02', estado: 422, mensaje: 'x' })).toMatchObject({ campo: 'causaRaiz' })
    expect(rechazoDe({ codigo: 'AP-CU159-03', estado: 409, trazaId: 't-1' })).toMatchObject({ estado: 409, trazaId: 't-1' })
    expect(rechazoDe({ codigo: 'AP-CU159-03', estado: 409 }).campo).toBeUndefined()
    expect(rechazoDe({ estado: 403, mensaje: 'No tenés acceso a esto.' }).mensaje).toBe('No tenés acceso a esto.')
    expect(rechazoDe(new Error('raw stack')).mensaje).toBe('No se pudo guardar. Probá de nuevo.')
  })
})
