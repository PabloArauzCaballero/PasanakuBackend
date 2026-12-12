import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { EstadoDeIncidenteOperativo, SaludDeServicioEstadoEnum, SeveridadDeIncidenteOperativo, type FichaDeServicio } from 'clientes/angular/auditoria'
import { GATEWAY } from '../../../nucleo/gateway'
import { fichaDesdeContrato, puertoFichaDeServicioHttp } from './ficha-de-servicio'

const GW = 'https://gateway.test/api/v1'
const valor = (items: readonly { etiqueta: string; valor: unknown }[], etiqueta: string) => items.find((i) => i.etiqueta === etiqueta)?.valor

// Synthetic contract response (declared as such): the shape of GET /indicadores/operacion/servicios/{id}.
const KYC: FichaDeServicio = {
  id: 'kyc',
  proposito: 'Expediente de identidad.',
  lenguaje: 'Java 21',
  stack: ['Java 21', 'Spring Boot 3.5.16', 'jOOQ 3.20.5', 'Outbox → Kafka'],
  esquema: 'kyc',
  rolDeBase: 'svc_kyc',
  prefijos: ['/kyc', '/identidad/verificaciones'],
  contrato: { ruta: 'servicios/kyc/src/main/resources/openapi/kyc.yaml', titulo: 'kyc', version: '1.1.0', rutas: 14 },
  salud: { servicio: 'kyc', estado: SaludDeServicioEstadoEnum.Arriba, latenciaMs: 7, disponibilidad30d: '97.00', presupuestoErrorRestante: '-500.0', minutosMedidos30d: 1000 },
  objetivoSlo: '99.5',
  sloIncumplido: true,
  incidentes: [
    { id: '00000000-0000-0000-0000-000000000001', codigo: 'INC-1', titulo: 'Sintético', severidad: SeveridadDeIncidenteOperativo.Sev2, sistemaAfectado: 'kyc', estado: EstadoDeIncidenteOperativo.Resuelto, detectadoEn: '2026-12-10T10:00:00Z', impactoUsuarios: 0 },
  ],
}

describe('ficha de servicio · contrato a ficha', () => {
  it('correcto: icono, stack, catálogo, salud con veredicto «SLO incumplido» en aviso, e incidentes', () => {
    const f = fichaDesdeContrato(KYC)
    expect(f).toMatchObject({ id: 'kyc', icono: 'escudo', lenguaje: 'Java 21', proposito: 'Expediente de identidad.' })
    expect(f.stack).toContain('Outbox → Kafka')
    expect(valor(f.identidad, 'Rol de base de datos')).toBe('svc_kyc')
    expect(valor(f.identidad, 'Prefijos de ruta')).toBe('/kyc  ·  /identidad/verificaciones')
    expect(valor(f.contrato, 'Título y versión')).toBe('kyc 1.1.0')
    expect(valor(f.salud, 'Estado ahora')).toBe('Operativo')
    expect(valor(f.salud, 'Presupuesto de error restante')).toBe('-500 %')
    expect(f.salud.find((i) => i.etiqueta === 'Veredicto del SLO')).toMatchObject({ tono: 'aviso' })
    expect(f.incidentes).toEqual([{ codigo: 'INC-1', titulo: 'Sintético', severidad: 'SEV2', estado: 'RESUELTO', detectado: '10 dic 2026, 06:00 (La Paz)' }])
  })

  it('límite: sin salud, sin módulo ni contrato y sin incidentes: «—» o «sin medición», nunca un valor inventado', () => {
    const f = fichaDesdeContrato({ id: 'nuevo', lenguaje: 'Java 21', stack: [], prefijos: [], incidentes: [] })
    expect(f.icono).toBe('servidor')
    expect(f.proposito).toBe('—')
    expect(valor(f.identidad, 'Módulo de la bóveda')).toBeUndefined()
    expect(valor(f.salud, 'Estado ahora')).toBe('Sin respuesta de la sonda')
    expect(valor(f.salud, 'Disponibilidad 30 días')).toBe('—')
    expect(valor(f.salud, 'Veredicto del SLO')).toBe('Sin medición todavía')
    expect(f.incidentes).toEqual([])
  })
})

describe('ficha de servicio · puerto contra el gateway', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  })

  it('correcto: pide la ficha del id en la ruta del contrato', async () => {
    const promesa = TestBed.runInInjectionContext(puertoFichaDeServicioHttp).obtener('kyc')
    TestBed.inject(HttpTestingController).expectOne(`${GW}/indicadores/operacion/servicios/kyc`).flush(KYC)
    await expect(promesa).resolves.toMatchObject({ id: 'kyc' })
  })

  it('inválido: un 404 rechaza la promesa (el cajón muestra su error accionable)', async () => {
    const promesa = TestBed.runInInjectionContext(puertoFichaDeServicioHttp).obtener('no-existe')
    TestBed.inject(HttpTestingController).expectOne(`${GW}/indicadores/operacion/servicios/no-existe`).flush({}, { status: 404, statusText: 'Not Found' })
    await expect(promesa).rejects.toBeTruthy()
  })
})
