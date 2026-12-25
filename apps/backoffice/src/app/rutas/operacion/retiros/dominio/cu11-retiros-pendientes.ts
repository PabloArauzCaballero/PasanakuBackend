import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { PaginaDeRetirosPendientes } from 'clientes/angular/nucleo-financiero/model/paginaDeRetirosPendientes'
import type { RetiroPendiente } from 'clientes/angular/nucleo-financiero/model/retiroPendiente'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

export type { RetiroPendiente }

/**
 * CU-11 / CU-149 · retiros que todavía no salieron (`listarRetirosPendientes`, `GET /contabilidad/retiros-pendientes`,
 * AUDITORIA_LEER). Cursor `(despuesDe, despuesDeId)` ascendente: el que más espera va primero. La fila no trae nombre,
 * cuenta ni destino.
 */
type Cursor = { a: string; b: string }

export function pedirRetirosPendientes(http: HttpClient, gateway: string): PedirPorCursor<RetiroPendiente, Cursor> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeRetirosPendientes>(http, `${gateway}/contabilidad/retiros-pendientes`, {
      limite,
      despuesDe: cursor?.a,
      despuesDeId: cursor?.b,
    })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoDespuesDe, p.proximoDespuesDeId) }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient`. */
export function pedidorDeRetirosPendientes(): PedirPorCursor<RetiroPendiente, Cursor> {
  return pedirRetirosPendientes(inject(HttpClient), inject(GATEWAY))
}

/** Desde cuántas horas un retiro se marca como demorado. */
export const HORAS_DE_DEMORA = 24

export const estaDemorado = (r: RetiroPendiente): boolean => r.horasEsperando >= HORAS_DE_DEMORA

/** Sin enviar y con la cuenta de destino todavía en su espera de seguridad (regla 91.3.3): esperar es lo correcto. */
export const estaEnfriando = (r: RetiroPendiente, ahora = Date.now()): boolean => r.estado === 'AUTORIZADA' && !!r.noAntesDe && Date.parse(r.noAntesDe) > ahora

/** «Menos de 1 h», «5 h», «1 día», «2 días y 3 h». */
export function esperaEnPalabras(horas: number): string {
  if (horas < 1) return 'Menos de 1 h'
  const dias = Math.floor(horas / 24)
  const resto = horas % 24
  if (dias === 0) return `${resto} h`
  const enDias = dias === 1 ? '1 día' : `${dias} días`
  return resto === 0 ? enDias : `${enDias} y ${resto} h`
}
