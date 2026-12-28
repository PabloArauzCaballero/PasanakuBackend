import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoConClave } from './contrato-erp'

/** Quién propone y quién confirma la cuenta bancaria de un proveedor (R-CTB-60): cualquiera de los dos, nunca la misma persona. */
export const CARGAR_CUENTA = ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'] as const

export type TipoDeCuenta = 'CORRIENTE' | 'AHORRO'

/** `CuentaDeProveedor` de `erp.yaml`. Del número solo llegan sus últimos cuatro dígitos. */
export type CuentaDeProveedor = {
  cuentaId: string
  entidadFinanciera: string
  tipoCuenta: TipoDeCuenta
  numeroEnmascarado: string
  moneda: string
  motivo: string
  /** `EN_ESPERA`: confirmada, y todavía no se le paga. */
  estado: 'PENDIENTE' | 'EN_ESPERA' | 'VIGENTE' | 'REEMPLAZADA' | 'DESCARTADA'
  propuestaEn: string
  /** La propuso esta cuenta de usuario: la puede retirar, no confirmar. */
  propuestaPorLaSesion: boolean
  pagableDesde?: string | null
}
export type NuevaCuenta = { entidadFinanciera: string; tipoCuenta: TipoDeCuenta; numeroCuenta: string; moneda: 'BOB'; motivo: string }

export const textosDeCuentas = {
  explicacion: 'Acá cobra el proveedor. La confirma otra persona, y después hay una espera antes de pagarle.',
  sinCuenta: 'Cargala para que otra persona la confirme antes de pagarle.',
  antesDeConfirmar: 'Antes de confirmar, comprobá la cuenta con el proveedor por un medio que ya conocías, no por el que avisó el cambio. Reemplaza a la anterior, y no se le paga hasta que pase la espera.',
  tipos: { CORRIENTE: 'Cuenta corriente', AHORRO: 'Caja de ahorro' } as const,
  estados: { PENDIENTE: 'Por confirmar', EN_ESPERA: 'En espera', VIGENTE: 'Vigente', REEMPLAZADA: 'Reemplazada', DESCARTADA: 'Descartada' } as const,
} as const

export function cuentasDeProveedor(terceroId: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<{ items: CuentaDeProveedor[] }>(() => `${gateway}/erp/terceros/${terceroId()}/cuentas`)
}

export function crearPropuestaDeCuenta(): (terceroId: string, cuenta: NuevaCuenta) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (terceroId, cuenta) => http.post(`${gateway}/erp/terceros/${terceroId}/cuentas`, cuenta, { context: contextoConClave() })
}

/** Confirmar lleva el número completo reescrito; descartar, nada. */
export function crearResolucionDeCuenta(): (terceroId: string, cuentaId: string, resultado: 'CONFIRMADA' | 'DESCARTADA', numeroCuenta?: string) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (terceroId, cuentaId, resultado, numeroCuenta) => http.post(`${gateway}/erp/terceros/${terceroId}/cuentas/${cuentaId}/resolucion`, { resultado, ...(numeroCuenta ? { numeroCuenta } : {}) }, { context: contextoConClave() })
}
