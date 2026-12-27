import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import type { ExpedienteEnRevision } from 'clientes/angular/kyc'
import { afterEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { TiraDeFotos } from './tira-de-fotos'

const VER = ['VERIFICACION_RESOLVER', 'DOCUMENTO_IDENTIDAD_VER']

function expediente(estado: string): ExpedienteEnRevision {
  return { verificacionId: 'v-1', usuarioId: 'u-1', nombreCompleto: 'Persona de prueba', estado, iniciadaEn: '2026-12-01T10:00:00-04:00', fotos: ['SELFIE'] } as unknown as ExpedienteEnRevision
}

async function montar(estado: string, permisos: string[]) {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
  })
  TestBed.inject(Sesion).abrir('t', permisos, 'r')
  const fixture = TestBed.createComponent(TiraDeFotos)
  fixture.componentRef.setInput('expediente', expediente(estado))
  await fixture.whenStable()
  const el = fixture.nativeElement as HTMLElement
  return { fixture, el, http: TestBed.inject(HttpTestingController), boton: () => el.querySelector<HTMLButtonElement>('ap-boton button') }
}

describe('TiraDeFotos · quién abre las fotos y para qué', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify())

  it('correcto: un expediente que espera decisión no pregunta y manda «revisión del alta»', async () => {
    const { el, http, boton } = await montar('EN_REVISION', VER)
    expect(el.querySelector('ap-grupo-radio')).toBeNull()
    boton()!.click()
    const pedido = http.expectOne((r) => r.url === 'http://gw/api/v1/identidad/verificaciones/v-1/fotos/SELFIE/contenido')
    expect(pedido.request.params.get('motivo')).toBe('REVISION_DEL_ALTA')
  })

  it('límite: uno ya resuelto no abre nada hasta elegir para qué', async () => {
    const { fixture, el, http, boton } = await montar('APROBADA', VER)
    expect(boton()!.disabled).toBe(true)
    expect(el.textContent).not.toContain('Revisión del alta')
    el.querySelector<HTMLInputElement>('input[value="RECLAMO_DEL_TITULAR"]')!.click()
    await fixture.whenStable()
    boton()!.click()
    const pedido = http.expectOne((r) => r.url.endsWith('/fotos/SELFIE/contenido'))
    expect(pedido.request.params.get('motivo')).toBe('RECLAMO_DEL_TITULAR')
  })

  it('inválido: sin el permiso del documento no hay botón y dice quién lo abre', async () => {
    const { el, boton } = await montar('EN_REVISION', ['VERIFICACION_RESOLVER'])
    expect(boton()).toBeNull()
    expect(el.textContent).toContain('El documento lo abre alguien de Cumplimiento')
  })
})
