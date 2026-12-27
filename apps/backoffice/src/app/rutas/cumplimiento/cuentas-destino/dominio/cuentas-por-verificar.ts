import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { CuentaEnCola as CuentaPorVerificar } from 'clientes/angular/entregas/model/cuentaEnCola'
import type { PaginaDeCuentasPorVerificar } from 'clientes/angular/entregas/model/paginaDeCuentasPorVerificar'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../../operacion/dominio/bandeja-por-cursor'

/**
 * CU-18 · las cuentas destino que esperan una decisión: `listarCuentasPorVerificar`, `GET /cuentas-bancarias/por-verificar`
 * (permiso `VERIFICACION_RESOLVER`), la que más espera primero.
 * Sin documento del titular ni número completo. `motivoNoPuedeDecidir` solo ayuda a la pantalla: el servidor vuelve a comprobarlo.
 */
export type { CuentaPorVerificar }
/** `fecha` nula es un cursor válido: la página terminó entre las cuentas sin fecha. Lo que manda es el id. */
export type CursorDeCuentas = { fecha: string | null; id: string }

export function pedirCuentasPorVerificar(http: HttpClient, gateway: string): PedirPorCursor<CuentaPorVerificar, CursorDeCuentas> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeCuentasPorVerificar>(http, `${gateway}/cuentas-bancarias/por-verificar`, { limite, despuesDeFecha: cursor?.fecha, despuesDeId: cursor?.id })
    return { items: p.items, siguiente: p.proximoId ? { fecha: p.proximoFecha ?? null, id: p.proximoId } : null }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient`. */
export function pedidorDeCuentasPorVerificar(): PedirPorCursor<CuentaPorVerificar, CursorDeCuentas> {
  return pedirCuentasPorVerificar(inject(HttpClient), inject(GATEWAY))
}
