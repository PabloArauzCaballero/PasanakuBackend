import { expediente, ID } from '../descargos/descargo.pruebas'

/** Ayudantes de prueba de las apelaciones. Datos SINTÉTICOS (regla 97.6): ningún dato real de personas ni de cuentas. */
export const FILA = { expedienteId: ID, codigoExpediente: 'EXP-PRUEBA-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, presentadaEn: '2026-12-08T10:00:00Z', resolverAntesDe: '2026-12-13T10:00:00Z', impedimento: null as string | null }
export const ALEGATO = 'El banco demoró el abono, adjunto el extracto'
export const apelacion = (sobre: Record<string, unknown> = {}) => ({ estado: 'PRESENTADA', argumento: ALEGATO, presentadaEn: '2026-12-08T10:00:00Z', resolverAntesDe: '2099-12-13T10:00:00Z', resolucion: null, resueltaEn: null, impedimento: null, ...sobre })
export const apelado = (sobre: Record<string, unknown> = {}) =>
  expediente({ estado: 'EN_GESTION_COBRANZA', descargo: { ...expediente().descargo, estado: 'RECHAZADO', resolucion: 'El comprobante no coincide', resueltoEn: '2026-12-07T10:00:00Z' }, apelacion: apelacion(sobre) })
