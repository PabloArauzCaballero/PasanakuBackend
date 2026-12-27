import { HttpClient, HttpContext } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { SIN_CLAVE_DE_IDEMPOTENCIA } from '../../../nucleo/idempotencia.interceptor'

/**
 * CU-15 · el extracto de otra persona. El archivo lo arma y lo sella el servidor: acá se pide y se guarda tal cual llega,
 * porque su huella tiene que coincidir con la que quedó registrada.
 *
 * Sin clave de idempotencia: no mueve dinero y cada pedido entrega un documento nuevo, con su propio código.
 */
export const FORMATOS = ['PDF', 'CSV'] as const
export const MOTIVOS = ['PEDIDO_DEL_TITULAR', 'RECLAMO', 'REQUERIMIENTO_AUTORIDAD', 'CONTROL_INTERNO'] as const
export type FormatoDeExtracto = (typeof FORMATOS)[number]
export type MotivoDeExtracto = (typeof MOTIVOS)[number]
export type PedidoDeExtracto = { cuenta: string; desde: string; hasta: string; formato: FormatoDeExtracto; motivo: MotivoDeExtracto }

export function crearPedirExtracto(): (p: PedidoDeExtracto) => Observable<Blob> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return ({ cuenta, ...resto }) =>
    http.post(`${gateway}/extractos`, { cuentaBilleteraId: cuenta, ...resto }, {
      responseType: 'blob',
      context: new HttpContext().set(SIN_CLAVE_DE_IDEMPOTENCIA, true),
    })
}

/** Sin nombre ni número de cuenta: queda en la carpeta de descargas del operador. */
export const nombreDelExtracto = (p: Pick<PedidoDeExtracto, 'desde' | 'hasta' | 'formato'>): string =>
  `extracto-aportaya-${p.desde}-a-${p.hasta}.${p.formato.toLowerCase()}`

export type ErroresDelPeriodo = { desde?: string; hasta?: string }

/** Lo mismo que rechaza el servidor (AP-CU15-04), dicho antes y en su campo. Compara fechas ISO como texto. */
export function errorDelPeriodo(desde: string, hasta: string, hoy: string): ErroresDelPeriodo {
  const dia = /^\d{4}-\d{2}-\d{2}$/
  if (!dia.test(desde)) return { desde: 'Elegí desde qué día.' }
  if (!dia.test(hasta)) return { hasta: 'Elegí hasta qué día.' }
  if (hasta > hoy) return { hasta: 'Como mucho, hasta hoy.' }
  if (desde > hasta) return { desde: 'Tiene que ser anterior al día final.' }
  if ((Date.parse(hasta) - Date.parse(desde)) / 86_400_000 >= 366) return { desde: 'Como mucho un año. Pedilo en partes.' }
  return {}
}
