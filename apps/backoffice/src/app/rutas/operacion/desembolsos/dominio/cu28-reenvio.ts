import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { EstadoDelReenvio } from 'clientes/angular/entregas/model/estadoDelReenvio'
import type { ConstanciaDeNoPago } from 'clientes/angular/entregas/model/constanciaDeNoPago'
import type { SalidaAprobacionDeReenvio } from 'clientes/angular/entregas/model/salidaAprobacionDeReenvio'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'

export type { ConstanciaDeNoPago, EstadoDelReenvio }

/** El patrón de la referencia en `entregas.yaml`: letras, números y separadores; entre 4 y 60. */
export const REFERENCIA = /^[A-Za-z0-9][A-Za-z0-9 ./_-]{3,59}$/

/**
 * CU-28 · volver a enviar una orden rechazada (`entregas.yaml` 7.6.0, R-DES-11). La pide ENTREGA_EJECUTAR y la aprueba
 * otra persona con ENTREGA_AUTORIZAR y segundo factor. Fábrica en contexto de inyección.
 */
export function reenvios() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const opciones = () => ({ context: contextoIdempotente() })
  return {
    consultar: (ordenId: string) => firstValueFrom(http.get<EstadoDelReenvio>(`${gateway}/desembolsos/${ordenId}/reenvio`)),
    pedir: (ordenId: string, constancias: ConstanciaDeNoPago[]) => firstValueFrom(http.post<EstadoDelReenvio>(`${gateway}/desembolsos/${ordenId}/reenvio`, { constancias }, opciones())),
    aprobar: (ordenId: string, pedidoId: string, cuentaDestinoId: string, evidenciaMfa: string) => http.post<SalidaAprobacionDeReenvio>(`${gateway}/desembolsos/${ordenId}/reenvio/aprobacion`, { pedidoId, cuentaDestinoId, evidenciaMfa }, opciones()),
  }
}
