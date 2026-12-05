import type { BilleteraDeSocio, PaginaDeMovimientosDeSocio, PaginaDeRetirosDeSocio, RetiroDeSocio } from 'clientes/angular/nucleo-financiero'
import type { SalidaDesafioDeStepUp, SalidaEvidenciaDeStepUp } from 'clientes/angular/identidad'
import type { Plano } from '../../src/app/nucleo/plano'
import { SOCIO_A } from './comunes'

type P<T> = Plano<T>
const bob = (monto: string) => ({ monto, moneda: 'BOB' as const })
const cuenta = (estadoVerificacion: 'PENDIENTE' | 'VERIFICADO', bloqueadoHasta: string | null = null) => ({ instrumentoId: '66660000-0000-4000-8000-000000000001', entidadFinanciera: 'Banco Sintético', enmascarado: '****4321', titularNombre: 'Tienda Sintética Uno', moneda: 'BOB' as const, estadoVerificacion, bloqueadoHasta, verificadoEn: estadoVerificacion === 'VERIFICADO' ? '2026-11-15T10:00:00Z' : null })

export const billetera = {
  ok: { socioId: SOCIO_A, cuentaBilleteraId: '11110000-0000-4000-8000-000000000001', moneda: 'BOB', disponible: bob('1840.50'), porLiberar: bob('450.00'), enRetiro: bob('300.00'), retirosHabilitados: true, cuentaBancaria: cuenta('VERIFICADO'), calculadoEn: '2026-12-05T11:00:00Z' } satisfies P<BilleteraDeSocio>,
  cero: { socioId: SOCIO_A, cuentaBilleteraId: null, moneda: 'BOB', disponible: bob('0.00'), porLiberar: bob('0.00'), enRetiro: bob('0.00'), retirosHabilitados: true, calculadoEn: '2026-12-05T11:00:00Z' } satisfies P<BilleteraDeSocio>,
  enEnfriamiento: { socioId: SOCIO_A, cuentaBilleteraId: '11110000-0000-4000-8000-000000000001', moneda: 'BOB', disponible: bob('1840.50'), porLiberar: bob('0.00'), enRetiro: bob('0.00'), retirosHabilitados: true, cuentaBancaria: cuenta('VERIFICADO', '2099-12-07T10:00:00Z'), calculadoEn: '2026-12-05T11:00:00Z' } satisfies P<BilleteraDeSocio>,
  sinCuentaVerificada: { socioId: SOCIO_A, cuentaBilleteraId: '11110000-0000-4000-8000-000000000001', moneda: 'BOB', disponible: bob('1840.50'), porLiberar: bob('0.00'), enRetiro: bob('0.00'), retirosHabilitados: true, cuentaBancaria: cuenta('PENDIENTE'), calculadoEn: '2026-12-05T11:00:00Z' } satisfies P<BilleteraDeSocio>,
  deshabilitada: { socioId: SOCIO_A, cuentaBilleteraId: '11110000-0000-4000-8000-000000000001', moneda: 'BOB', disponible: bob('1840.50'), porLiberar: bob('0.00'), enRetiro: bob('0.00'), retirosHabilitados: false, calculadoEn: '2026-12-05T11:00:00Z' } satisfies P<BilleteraDeSocio>,
}
export const movimientos = {
  ok: { items: [
    { movimientoId: '22220000-0000-4000-8000-000000000001', tipo: 'RETIRO', importe: bob('-300.00'), saldoDespues: bob('1840.50'), compraId: null, ordenRetiroId: '33330000-0000-4000-8000-000000000001', creadoEn: '2026-12-04T15:00:00Z' },
    { movimientoId: '22220000-0000-4000-8000-000000000002', tipo: 'VENTA_LIBERADA', importe: bob('450.00'), saldoDespues: bob('2140.50'), compraId: 'b1a2c3d4-0000-4000-8000-000000000002', ordenRetiroId: null, creadoEn: '2026-12-02T09:00:00Z' },
    { movimientoId: '22220000-0000-4000-8000-000000000003', tipo: 'REVERSA', importe: bob('-120.50'), saldoDespues: bob('1690.50'), compraId: 'b1a2c3d4-0000-4000-8000-000000000003', ordenRetiroId: null, creadoEn: '2026-11-29T09:00:00Z' },
  ], proximoCursor: null } satisfies P<PaginaDeMovimientosDeSocio>,
  vacio: { items: [], proximoCursor: null } satisfies P<PaginaDeMovimientosDeSocio>,
  /** Nivel LÍMITE (R0-637 H2): una página llena (50) con `proximoCursor`, y la página siguiente, la última. */
  llena: { items: Array.from({ length: 50 }, (_, i) => movimiento(i)), proximoCursor: 'cursor-sintetico-2' } satisfies P<PaginaDeMovimientosDeSocio>,
  segunda: { items: [movimiento(50), movimiento(51)], proximoCursor: null } satisfies P<PaginaDeMovimientosDeSocio>,
}
export const retiro: P<RetiroDeSocio> = { ordenRetiroId: '33330000-0000-4000-8000-000000000002', estado: 'EN_REVISION', monto: bob('500.00'), costoRetiro: bob('0.00'), montoNeto: bob('500.00'), destinoEnmascarado: 'Banco Sintético ****4321', solicitadoEn: '2026-12-05T11:05:00Z', pagadoEn: null }
function movimiento(i: number) {
  const n = String(i + 1).padStart(12, '0')
  return { movimientoId: `22220000-0000-4000-8000-${n}`, tipo: 'VENTA_LIBERADA' as const, importe: bob('10.00'), saldoDespues: bob(`${1000 - i * 10}.00`), compraId: null, ordenRetiroId: null, creadoEn: '2026-11-01T09:00:00Z' }
}
export const retiros = {
  ok: { items: [{ ...retiro, ordenRetiroId: '33330000-0000-4000-8000-000000000001', estado: 'EN_PROCESO', monto: bob('300.00'), montoNeto: bob('300.00'), solicitadoEn: '2026-12-04T15:00:00Z' }], proximoCursor: null } satisfies P<PaginaDeRetirosDeSocio>,
  vacio: { items: [], proximoCursor: null } satisfies P<PaginaDeRetirosDeSocio>,
  llena: { items: Array.from({ length: 50 }, (_, i) => ({ ...retiro, ordenRetiroId: `33330000-0000-4000-8001-${String(i + 1).padStart(12, '0')}`, estado: 'PAGADA' as const })), proximoCursor: 'cursor-sintetico-r2' } satisfies P<PaginaDeRetirosDeSocio>,
  segunda: { items: [{ ...retiro, ordenRetiroId: '33330000-0000-4000-8001-000000000051', estado: 'PAGADA' }], proximoCursor: null } satisfies P<PaginaDeRetirosDeSocio>,
}
export const desafio: P<SalidaDesafioDeStepUp> = { desafioId: '44440000-0000-4000-8000-000000000001', expiraEn: '2026-12-05T11:10:00Z' }
export const evidencia: P<SalidaEvidenciaDeStepUp> = { evidencia: 'evidencia.sintetica.firmada', expiraEn: '2026-12-05T11:10:00Z', jti: '55550000-0000-4000-8000-000000000001' }
