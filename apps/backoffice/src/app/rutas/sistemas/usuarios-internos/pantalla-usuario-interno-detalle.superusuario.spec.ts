import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { ActivatedRoute, provideRouter } from '@angular/router'
import { describe, expect, it } from 'vitest'
import type { UsuarioInternoDetalle } from 'clientes/angular/identidad'
import { Sesion } from '../../../nucleo/sesion'
import { GATEWAY } from '../../../nucleo/gateway'
import { estabilizar, pulsar } from '../compartido/pruebas.apoyo'
import { PantallaUsuarioInternoDetalle } from './pantalla-usuario-interno-detalle'

const USUARIO_DETALLE: UsuarioInternoDetalle = {
  id: '00000000-0000-4000-8000-000000000001',
  usuarioId: 'usr-1',
  codigoPublico: 'USR-001',
  nombres: 'Carlos',
  apellidos: 'Mamani',
  correo: 'carlos.mamani@aportaya.bo',
  telefono: '+59171234567',
  departamento: 'RIESGOS',
  cargo: 'Analista de Riesgo',
  roles: ['RISK_ANALYST'],
  permisosEfectivos: ['ALERTAS_RIESGO_LEER', 'SCORE_CONSULTAR'],
  estado: 'ACTIVO',
  tieneSegundoFactor: true,
  debeCambiarContrasena: false,
}

describe('PantallaUsuarioInternoDetalle · un superusuario suspendido de urgencia (CU-08)', () => {
  async function fichaDe(u: UsuarioInternoDetalle) {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }, { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => u.id } } } }],
    })
    const http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('token', ['USUARIOS_INTERNOS_GESTIONAR'], 'OPERADOR')
    const f = TestBed.createComponent(PantallaUsuarioInternoDetalle)
    f.detectChanges()
    http.expectOne(`http://gw/api/v1/usuarios-internos/${u.id}`).flush(u)
    return estabilizar(f)
  }

  it('avisa que espera a otra persona y no ofrece reactivar ni dar de baja', async () => {
    const el = await fichaDe({ ...USUARIO_DETALLE, estado: 'SUSPENDIDO', roles: [], permisosEfectivos: [], revisionDeSuspension: { solicitudId: 'sol-1', sinOtroSuperusuario: true } })
    expect(el.textContent).toContain('La suspensión espera que otra persona la revise')
    expect(el.textContent).toContain('No queda ningún superusuario que pueda entrar')
    expect(el.textContent).not.toContain('Reactivar cuenta')
    expect(el.textContent).not.toContain('Dar de baja')
  })

  it('suspender a un superusuario dice antes de confirmar que otra persona lo revisa', async () => {
    const el = await fichaDe({ ...USUARIO_DETALLE, roles: ['SUPER_ADMIN'] })
    pulsar(el, 'Suspender cuenta')
    TestBed.tick()
    expect(el.querySelector('dialog[open]')!.textContent).toContain('otra persona tiene que revisar la suspensión')
  })
})
