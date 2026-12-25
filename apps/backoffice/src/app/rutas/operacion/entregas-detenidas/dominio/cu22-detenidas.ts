import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntregaDetenida } from 'clientes/angular/entregas/model/entregaDetenida'
import type { PaginaDeEntregasDetenidas } from 'clientes/angular/entregas/model/paginaDeEntregasDetenidas'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'
import { textosDetenidas } from '../textos'

export type { EntregaDetenida }

/** `listarEntregasDetenidas` (entregas 6.2.0): sin importes ni datos de personas. */
export function pedidorDeDetenidas(): PedirPorCursor<EntregaDetenida, string> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/entregas/automaticas/detenidas`
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaDeEntregasDetenidas>(http, url, { limite, despuesDe: cursor })
    return { items: p.items, siguiente: p.items.length > 0 ? (p.proximo ?? null) : null }
  }
}

/** Dos actos de dos personas. Repetir cualquiera no paga dos veces: el sistema usa siempre la misma clave por período. */
export function crearRetoma(): { pedir: (periodoId: string, motivo: string) => Observable<unknown>; confirmar: (periodoId: string) => Observable<unknown> } {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/entregas/automaticas`
  return {
    pedir: (id, motivo) => http.post(`${base}/${encodeURIComponent(id)}/retoma`, { motivo }),
    confirmar: (id) => http.post(`${base}/${encodeURIComponent(id)}/retoma/confirmacion`, null),
  }
}

const E = textosDetenidas.errores
export type Rechazo = { mensaje: string; campo: boolean; cambioLaLista: boolean }
/** El rechazo en palabras de la pantalla, nunca el texto crudo del servidor. */
export function rechazoDeLaRetoma(e: ErrorTraducido): Rechazo {
  const dice = (mensaje: string, cambioLaLista = false, campo = false): Rechazo => ({ mensaje, campo, cambioLaLista })
  if (e.codigo === 'AP-CU22-27' || e.estado === 404) return dice(E.yaNoFallida, true)
  if (e.codigo === 'AP-CU22-28' || e.estado === 409) return dice(E.conflicto, true)
  if (e.codigo === 'AP-CU22-29') return dice(E.mismaPersona)
  if (e.codigo === 'AP-CU22-30') return dice(E.motivo, false, true)
  if (e.estado === 403) return dice(E.sinPermiso)
  return dice(e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : E.generico)
}
