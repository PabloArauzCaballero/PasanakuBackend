import { provideHttpClient } from '@angular/common/http'
import { provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import type { ExpedienteEnRevision } from 'clientes/angular/kyc'
import { describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { VistaDecisionDelExpediente } from './vista-decision-del-expediente'

const EN_REVISION = {
  verificacionId: 'v-1', usuarioId: 'u-1', nombreCompleto: 'Persona de prueba', estado: 'EN_REVISION', iniciadaEn: '2026-12-01T10:00:00-04:00',
  documentoVigente: true, fechaExpiracionDocumento: '2031-01-01', fotos: ['ANVERSO', 'REVERSO', 'SELFIE', 'PERFIL_IZQUIERDO', 'PERFIL_DERECHO'],
} as unknown as ExpedienteEnRevision

async function montar(permisos: string[]): Promise<HTMLElement> {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
  })
  TestBed.inject(Sesion).abrir('t', permisos, 'r')
  const fixture = TestBed.createComponent(VistaDecisionDelExpediente)
  fixture.componentRef.setInput('expediente', EN_REVISION)
  await fixture.whenStable()
  return fixture.nativeElement as HTMLElement
}

describe('VistaDecisionDelExpediente · quién no ve el documento', () => {
  it('correcto: quien lo ve decide sin avisos de cargo', async () => {
    const el = await montar(['VERIFICACION_RESOLVER', 'DOCUMENTO_IDENTIDAD_VER'])
    expect(el.textContent).not.toContain('lo resuelve alguien de Cumplimiento')
    expect(el.querySelector('ap-decision-de-expediente')).not.toBeNull()
  })

  it('inválido: quien no lo ve lee que lo resuelve Cumplimiento', async () => {
    const el = await montar(['VERIFICACION_RESOLVER'])
    expect(el.textContent).toContain('Este expediente lo resuelve alguien de Cumplimiento')
    expect(el.querySelector('ap-decision-de-expediente')).toBeNull()
  })
})
