import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../../operacion/dominio/bandeja-por-cursor'

/**
 * CU-18 · las cuentas destino que esperan una decisión: `listarCuentasPorVerificar`, `GET /cuentas-bancarias/por-verificar`
 * (permiso `VERIFICACION_RESOLVER`), la que más espera primero.
 *
 * DOBLE DECLARADO (regla 65): el contrato está acordado pero todavía no está en `entregas.yaml` (espera a #1040 y #1052).
 * Estos tipos son su espejo y se reemplazan por los generados. Sin documento del titular ni número completo.
 */
export type MotivoNoPuedeDecidir = 'TITULAR' | 'LA_RECHAZO'
export type CuentaPorVerificar = {
  cuentaId: string
  estado: 'PENDIENTE' | 'EN_REVISION'
  entidadFinanciera: string
  tipoCuenta: 'AHORRO' | 'CORRIENTE' | 'BILLETERA'
  moneda: string
  numeroEnmascarado: string
  titularNombre: string
  /** Nula en las cuentas registradas antes de guardar esta fecha: son las más viejas y salen primero. */
  enEsperaDesde?: string | null
  /** Por qué ESTA sesión no puede decidirla; nulo si puede. El servidor lo vuelve a comprobar al decidir. */
  motivoNoPuedeDecidir?: MotivoNoPuedeDecidir | null
}
type Pagina = { items: CuentaPorVerificar[]; proximoFecha?: string | null; proximoId?: string | null }
/** `fecha` nula es un cursor válido: la página terminó entre las cuentas sin fecha. Lo que manda es el id. */
export type CursorDeCuentas = { fecha: string | null; id: string }

export function pedirCuentasPorVerificar(http: HttpClient, gateway: string): PedirPorCursor<CuentaPorVerificar, CursorDeCuentas> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<Pagina>(http, `${gateway}/cuentas-bancarias/por-verificar`, { limite, despuesDeFecha: cursor?.fecha, despuesDeId: cursor?.id })
    return { items: p.items, siguiente: p.proximoId ? { fecha: p.proximoFecha ?? null, id: p.proximoId } : null }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient`. */
export function pedidorDeCuentasPorVerificar(): PedirPorCursor<CuentaPorVerificar, CursorDeCuentas> {
  return pedirCuentasPorVerificar(inject(HttpClient), inject(GATEWAY))
}
