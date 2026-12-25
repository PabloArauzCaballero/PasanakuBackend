import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { CierreDeOrden } from 'clientes/angular/inversiones/model/cierreDeOrden'
import type { EntradaCierreDeOrden } from 'clientes/angular/inversiones/model/entradaCierreDeOrden'
import type { ListaDeOrdenesSinRespuesta } from 'clientes/angular/inversiones/model/listaDeOrdenesSinRespuesta'
import type { OrdenSinRespuesta } from 'clientes/angular/inversiones/model/ordenSinRespuesta'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { pedirJson } from '../../dominio/bandeja-por-cursor'
import { textosSinRespuesta } from '../textos'

export type { CierreDeOrden, EntradaCierreDeOrden, OrdenSinRespuesta }

/** `listarOrdenesSinRespuesta` (inversiones 1.4.0): la más vieja primero. El contrato no tiene cursor: una sola página. */
export function pedidorDeSinRespuesta(): PedirPorCursor<OrdenSinRespuesta, string> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/inversiones/ordenes-sin-respuesta`
  return async ({ limite }) => {
    const p = await pedirJson<ListaDeOrdenesSinRespuesta>(http, url, { limite })
    return { items: p.ordenes, siguiente: null }
  }
}

/** Pedir con su clave (la misma si se repite el mismo envío), y decidir otra persona. */
export function crearCierres(): {
  pedir: (ordenId: string, clave: string, cuerpo: EntradaCierreDeOrden) => Observable<CierreDeOrden>
  autorizar: (cierreId: string) => Observable<CierreDeOrden>
  descartar: (cierreId: string, motivo: string) => Observable<CierreDeOrden>
} {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/inversiones`
  return {
    pedir: (id, clave, cuerpo) => http.post<CierreDeOrden>(`${base}/ordenes/${encodeURIComponent(id)}/cierres`, cuerpo, { headers: { 'Idempotency-Key': clave } }),
    autorizar: (id) => http.post<CierreDeOrden>(`${base}/cierres/${encodeURIComponent(id)}/autorizacion`, null),
    descartar: (id, motivo) => http.post<CierreDeOrden>(`${base}/cierres/${encodeURIComponent(id)}/descarte`, { motivo }),
  }
}

const E = textosSinRespuesta.errores
/** El rechazo en palabras de la pantalla, nunca el texto crudo del servidor. */
export function rechazoDelCierre(e: ErrorTraducido): { mensaje: string; cambioLaLista: boolean } {
  const dice = (mensaje: string, cambioLaLista = false) => ({ mensaje, cambioLaLista })
  switch (e.codigo) {
    case 'AP-CU122-02':
      return dice(E.noCoincide)
    case 'AP-CU122-06':
      return dice(E.todavia)
    case 'AP-CU122-10':
      return dice(E.mismaPersona)
    case 'AP-CU122-01':
    case 'AP-CU122-05':
    case 'AP-CU122-07':
    case 'AP-CU122-08':
    case 'AP-CU122-09':
      return dice(E.cambio, true)
  }
  if (e.estado === 403) return dice(E.sinPermiso)
  return dice(e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : E.generico)
}
