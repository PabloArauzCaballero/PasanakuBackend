import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaLiberacionDeRetiros } from 'clientes/angular/nucleo-financiero/model/entradaLiberacionDeRetiros'
import type { SalidaLiberacionDeRetiros } from 'clientes/angular/nucleo-financiero/model/salidaLiberacionDeRetiros'
import type { TitularDeRetiroPendiente } from 'clientes/angular/nucleo-financiero/model/titularDeRetiroPendiente'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import { textosRetiros } from '../textos'

export type Firma = 'proponer' | 'autorizar'
type Firmar = (ordenId: string) => Observable<SalidaLiberacionDeRetiros>

/** Sobre qué negocio se va a firmar. Se pide de a uno y el servidor deja rastro de cada lectura. */
export function crearConsultaDelTitular(): (ordenId: string) => Observable<TitularDeRetiroPendiente> {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/contabilidad/retiros-pendientes`
  return (id) => http.get<TitularDeRetiroPendiente>(`${base}/${id}/titular`)
}

/**
 * CU-149 · las dos firmas de un retiro de negocio que no sale solo (`proponerLiberacionDeRetiros` y
 * `autorizarLiberacionDeRetiros`, TESORERIA_OPERAR). Ninguna paga. De a uno: quien firma mira ese retiro. La declaración va
 * siempre en `true` porque sin marcarla el diálogo no deja firmar.
 */
export function crearLiberacion(): Record<Firma, Firmar> {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/contabilidad/retiros-pendientes`
  const cuerpo = (ordenId: string): EntradaLiberacionDeRetiros => ({ ordenIds: [ordenId], declaroNoTenerParte: true })
  return {
    proponer: (id) => http.post<SalidaLiberacionDeRetiros>(`${base}/liberaciones`, cuerpo(id)),
    autorizar: (id) => http.post<SalidaLiberacionDeRetiros>(`${base}/liberaciones/autorizacion`, cuerpo(id)),
  }
}

/** CU-145 · R-PUB-54 · quien firma declara, por sí mismo, que no tiene relación con ese negocio. Vale un año. */
export function crearDeclaracion(): (socioId: string) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (socioId) => http.post(`${gateway}/socios/${socioId}/declaraciones-sin-vinculo`, { declaroNoTenerRelacion: true })
}

const E = textosRetiros.liberacion.errores
/** El rechazo en palabras de la pantalla, nunca el texto crudo del servidor. */
export function rechazoDeLaFirma(e: ErrorTraducido): { mensaje: string; cambioLaLista: boolean; faltaDeclarar?: boolean } {
  const dice = (mensaje: string, cambioLaLista = false) => ({ mensaje, cambioLaLista })
  if (e.codigo === 'AP-CU11-29') return { ...dice(E.faltaDeclarar), faltaDeclarar: true }
  if (e.codigo === 'AP-CU00-02') return dice(E.enProceso)
  if (e.codigo === 'AP-CU11-23' || e.estado === 404 || e.estado === 409) return dice(E.cambio, true)
  if (e.codigo === 'AP-CU11-24') return dice(E.otraPersona)
  if (e.codigo === 'AP-CU11-26') return dice(E.sinComprobar)
  if (e.estado === 403) return dice(E.sinPermiso)
  const sinRespuesta = e.sinConexion || e.tiempoAgotado || e.estado === 502 || e.estado === 504
  return dice(sinRespuesta ? E.sinConfirmar : E.generico)
}
