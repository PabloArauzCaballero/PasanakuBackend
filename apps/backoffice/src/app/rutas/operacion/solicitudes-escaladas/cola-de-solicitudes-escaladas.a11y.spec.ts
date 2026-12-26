import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { configurar, GW, responder } from '../comun/bandeja.apoyo'
import { ColaDeSolicitudesEscaladas } from './cola-de-solicitudes-escaladas'

const FILA = {
  solicitudId: '9f1c2b7e-3a54-4d0e-8a61-5b7d2c9e4f10', usuarioId: 'usuario-1', postulante: 'Persona 1', grupoId: 'grupo-1', grupoCodigo: 'PSK-0042',
  cuposSolicitados: 1, estado: 'PENDIENTE', fechaSolicitud: '2026-09-10T10:00:00Z', escaladaEn: '2026-09-12T10:00:00Z',
}

describe('ColaDeSolicitudesEscaladas · accesibilidad', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const mostrar = async (filas: object[], ...permisos: string[]) => {
    TestBed.inject(Sesion).abrir('t', permisos, 'r')
    const f = TestBed.createComponent(ColaDeSolicitudesEscaladas)
    f.detectChanges()
    await responder(f, http.expectOne(`${GW}/grupos/solicitudes-escaladas`), filas)
    return f.nativeElement as HTMLElement
  }

  it('sin violaciones con filas y acceso al expediente', async () => {
    expect(await axe(await mostrar([FILA], 'SOLICITUD_INGRESO_VER', 'SOLICITUD_INGRESO_RESOLVER'))).toHaveNoViolations()
  })

  it('sin violaciones con filas y sin acceso a Admisiones', async () => {
    expect(await axe(await mostrar([FILA], 'SOLICITUD_INGRESO_VER'))).toHaveNoViolations()
  })

  it('sin violaciones con la cola vacía', async () => {
    expect(await axe(await mostrar([], 'SOLICITUD_INGRESO_VER'))).toHaveNoViolations()
  })
})
