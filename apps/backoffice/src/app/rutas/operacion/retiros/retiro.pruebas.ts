import type { HttpTestingController } from '@angular/common/http/testing'
import { expect } from 'vitest'
import type { RetiroEnRevision } from './dominio/cu11-retiros-en-revision'

/**
 * Ayudantes de prueba del retiro con step-up v2 (B-59), **contra doble** de identidad 1.2.0 y nucleo-financiero 1.8.0
 * (EJEC-13/EJEC-10, no integrados en esta rama; regla 65). Datos SINTÉTICOS.
 */
export const CODIGO = '123456'
export const EVIDENCIA = 'v2.'.padEnd(40, 'e')

/** Una orden en revisión como la devuelve la bandeja del servidor: lo solicitado es lo que se firma. */
export function ordenEnRevision(id: string, solicitado = '1500.00'): RetiroEnRevision {
  const d = (monto: string) => ({ monto, moneda: 'BOB' })
  return { ordenRetiroId: id, cuentaBilleteraId: '00000000-0000-4000-8000-000000000050', solicitadaPor: '00000000-0000-4000-8000-000000000060', solicitado: d(solicitado), costo: d('3.50'), neto: d('1496.50'), mfaVerificado: true, solicitadaEn: '2026-12-01T14:00:00Z', ventanaEnfriamientoHasta: null, puedeDecidir: true } as RetiroEnRevision
}

/** Atiende el desafío atado y su verificación, comprobando que la atadura es EXACTAMENTE la del acto, la orden y lo solicitado. */
export function firmarRetiro(http: HttpTestingController, gw: string, acto: 'APROBAR_RETIRO' | 'RECHAZAR_RETIRO', orden: string, monto = '1500.00'): void {
  const desafio = http.expectOne(`${gw}/sesiones/desafios`)
  expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-nucleo-financiero', acto, recurso: orden, monto, moneda: 'BOB' })
  desafio.flush({ desafioId: 'd1', expiraEn: '2026-12-02T10:05:00Z' })
  const verificacion = http.expectOne(`${gw}/sesiones/desafios/d1/verificacion`)
  expect(verificacion.request.body).toEqual({ factor: { tipo: 'TOTP', valor: CODIGO } })
  verificacion.flush({ evidencia: EVIDENCIA, expiraEn: '2026-12-02T10:05:00Z', jti: 'j1' })
}
