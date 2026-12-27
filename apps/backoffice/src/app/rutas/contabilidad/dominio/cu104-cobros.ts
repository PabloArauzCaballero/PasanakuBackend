import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { aCentavos, deCentavos } from './cu101-presupuestos'
import { ANULACION_SIN_ASENTAR, cargadorErpPorCursor, contextoConClave, type Importe } from './contrato-erp'

/**
 * CU-104 · Cobrar una cuenta por cobrar.
 *
 * Contrato real: `POST /erp/cuentas-por-cobrar` (`abrirCuentaPorCobrar`) y
 * `POST /erp/cuentas-por-cobrar/{cuentaId}/cobros` (`registrarCobro`), y el listado
 * `GET /erp/cuentas-por-cobrar` (`listarCuentasPorCobrar`, cursor (fechaVencimiento, id) descendente).
 *
 * `erp.yaml` declara además que **no hay operación para marcar una cuenta como
 * incobrable**: la tabla es append-only y el estado se decide al insertar. La pantalla
 * por lo tanto muestra `INCOBRABLE` pero no ofrece declararlo.
 */
export type EstadoCuentaPorCobrar = 'PENDIENTE' | 'COBRADA_PARCIAL' | 'COBRADA' | 'INCOBRABLE' | 'ANULADA' | 'ACREDITADA'
export type FormaDeCobro = 'TRANSFERENCIA' | 'QR' | 'TARJETA' | 'EFECTIVO'

export type OrigenCuentaPorCobrar = 'FACTURA_PUBLICIDAD' | 'OTRO' | 'VENTA_SERVICIO'

/** `CuentaPorCobrarEnLista` de `erp.yaml`. Una cuenta puede no tener tercero: ambos campos son nulables. */
export type CuentaPorCobrar = {
  cuentaPorCobrarId: string
  origenTipo: OrigenCuentaPorCobrar
  origenId: string
  terceroComercialId?: string | null
  terceroRazonSocial?: string | null
  fechaVencimiento: string
  estado: EstadoCuentaPorCobrar
  monto: Importe
  cobrado: Importe
  /** Lo que le bajaron sus notas de crédito (R-CTB-59): no es plata que entró. */
  acreditado?: Importe
  saldoPendiente: Importe
  /** Cierto si alguien pidió anularla y falta que otra persona responda: no se cobra (AP-CU210-07). */
  anulacionPendiente?: boolean
  /** Cierto si esta cuenta de usuario la abrió: su cobro lo registra otra persona (R-CTB-52). Lo resuelve el servidor. */
  abiertaPorLaSesion?: boolean
  /** Cierto si no consta quién la abrió: no se cobra hasta que alguien la reconfirme. */
  sinAutor?: boolean
  /** Cuántos asientos le faltan en el libro: el de la cuenta y uno por cobro o nota de crédito. */
  sinAsentar?: number
  /** Se anuló y el libro todavía no hizo su contra-asiento. */
  anulacionSinAsentar?: boolean
  /** Falso si este ambiente todavía no registra cobros: lo dice el servidor. */
  cobroHabilitado?: boolean
}

/** Lo que el libro todavía no asentó, o `null` si está todo. */
export function faltaAsentar(cuenta: CuentaPorCobrar): string | null {
  if (cuenta.anulacionSinAsentar) return ANULACION_SIN_ASENTAR
  const faltan = cuenta.sinAsentar ?? 0
  if (faltan === 0) return null
  return faltan === 1 ? 'Sin asentar' : `Sin asentar: ${faltan} movimientos`
}

/** Lo acreditado, en centavos: cero si la cuenta no tiene notas de crédito. */
const acreditadoDe = (cuenta: CuentaPorCobrar) => aCentavos(cuenta.acreditado?.monto ?? '0.00')

/** `calcularSaldoPendiente` (átomo de CU-104): `monto - monto_cobrado - acreditado`, en centavos enteros. */
export function saldoPendienteDe(cuenta: CuentaPorCobrar): Importe {
  return { monto: deCentavos(aCentavos(cuenta.monto.monto) - aCentavos(cuenta.cobrado.monto) - acreditadoDe(cuenta)), moneda: cuenta.monto.moneda }
}

/** Una cuenta incobrable no se cobra (`AP-CU104-03`); una ya cobrada tampoco tiene qué cobrar. */
export function admiteCobro(cuenta: CuentaPorCobrar): boolean {
  return !cuenta.anulacionPendiente && cuenta.estado !== 'ANULADA' && cuenta.estado !== 'INCOBRABLE' && cuenta.estado !== 'COBRADA' && aCentavos(cuenta.saldoPendiente.monto) > 0
}

export function motivoParaNoCobrar(cuenta: CuentaPorCobrar, tienePermiso: boolean): string | null {
  if (cuenta.cobroHabilitado === false && admiteCobro(cuenta)) return 'En este ambiente todavía no se registran cobros. La cuenta queda abierta; el cobro se registra acá cuando se habilite.'
  if (!tienePermiso) return 'Registrar el cobro es de Tesorería: esta cuenta no tiene CONTABILIDAD_ERP_COBRAR.'
  if (cuenta.estado === 'ANULADA') return 'Cuenta anulada: no se cobra.'
  if (cuenta.anulacionPendiente) return 'Alguien pidió anular esta cuenta. No se cobra hasta que otra persona responda.'
  if (cuenta.estado === 'INCOBRABLE') return 'Cuenta declarada incobrable: no admite cobros.'
  if (cuenta.estado === 'ACREDITADA') return 'Una nota de crédito dejó esta cuenta sin saldo: no hay nada que cobrar.'
  if (!admiteCobro(cuenta)) return 'La cuenta no tiene saldo pendiente que cobrar.'
  if (cuenta.sinAutor) return 'No consta quién abrió esta cuenta. Alguien la tiene que reconfirmar en Compras, «Por reconfirmar».'
  if (cuenta.abiertaPorLaSesion) return 'Quien abrió la cuenta no registra su cobro. Lo tiene que registrar otra persona.'
  return null
}

/** Se pide anular una cuenta sin cobros vigentes, sin notas de crédito y sin otra anulación en curso (AP-CU210-02 y 03). */
export function admiteAnulacion(cuenta: CuentaPorCobrar): boolean {
  return cuenta.estado !== 'ANULADA' && !cuenta.anulacionPendiente && aCentavos(cuenta.cobrado.monto) === 0 && acreditadoDe(cuenta) === 0
}

/** El cobro no puede exceder el saldo: el excedente no se acredita a otra cuenta (`AP-CU104-02`). */
export function cobroExcedeElSaldo(cuenta: CuentaPorCobrar, monto: string): boolean {
  return aCentavos(monto) > aCentavos(cuenta.saldoPendiente.monto)
}

/** Las cuentas por cobrar, para la tabla: `GET /erp/cuentas-por-cobrar` por cursor, en el orden del servidor. */
export function cargadorDeCuentas(): CargadorDePagina<CuentaPorCobrar> {
  return cargadorErpPorCursor<CuentaPorCobrar>(inject(HttpClient), `${inject(GATEWAY)}/erp/cuentas-por-cobrar`)
}

/** `POST /erp/cuentas-por-cobrar/{cuentaId}/cobros`, con clave nueva por intento. */
export function crearCobro(): (cuentaId: string, cobro: { monto: string; formaCobro: FormaDeCobro }) => Observable<CuentaPorCobrar> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (cuentaId, cobro) =>
    http.post<CuentaPorCobrar>(`${gateway}/erp/cuentas-por-cobrar/${cuentaId}/cobros`, cobro, { context: contextoConClave() })
}
