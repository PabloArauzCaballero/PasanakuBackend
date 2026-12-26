import { httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'

/** `LiquidacionPendiente` de `publicidad.yaml`: importes como cadena, con la moneda de la cuenta. */
export type LiquidacionPendiente = {
  cuentaPublicitariaId: string
  razonSocialFacturacion: string
  periodo: string
  consumo: string
  facturado: string
  pendiente: string
  /** Con importe, el mes cobró de más: la cuenta no se liquida hasta corregirlo (AP-CU114-11). */
  facturadoDeMas: string
  moneda: 'BOB' | 'USD'
  /** El mes ya se liquidó y después entró consumo: va en la factura siguiente. */
  liquidado: boolean
}

export type PaginaDePendientes = { items: LiquidacionPendiente[]; proximoPeriodo?: string | null; proximaCuenta?: string | null }

/** CU-114 · los meses terminados con consumo sin facturar, del más viejo al más nuevo: el tope del contrato por página. */
export function recursoDePendientes() {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDePendientes>(() => `${gateway}/publicidad/liquidaciones-pendientes?limite=100`)
}
