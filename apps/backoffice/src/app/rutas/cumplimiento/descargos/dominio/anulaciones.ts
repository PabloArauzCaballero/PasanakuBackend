import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import type { EstadoDeAnulacion, PaginaDeAnulacionesPendientes, ResumenDeAnulacionPendiente } from 'clientes/angular/garantia'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'
import { textosAnulacion } from '../textos-anulacion'

/**
 * R-GAR-32 (garantia 6.0.0) · anular un expediente pide dos personas: una propone con motivo y otra confirma. Confirmar
 * manda el `propuestaId` que se vio y el segundo factor atado al expediente y su importe; la regla la hacen cumplir el servidor y la base, no la pantalla.
 */
export type { EstadoDeAnulacion, ResumenDeAnulacionPendiente }

/** `motivo` del contrato: `maxLength: 300`. */
export const MAX_MOTIVO_DE_ANULACION = 300

export function cargadorDeAnulaciones(): CargadorDePagina<ResumenDeAnulacionPendiente> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/incumplimientos/anulaciones`
  return async ({ pagina, tamano }) => {
    const r = await firstValueFrom(http.get<PaginaDeAnulacionesPendientes>(url, { params: { pagina, limite: tamano } }))
    return { filas: [...r.items], total: r.total }
  }
}

export function crearAnulacion() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const de = (id: string) => `${gateway}/incumplimientos/${encodeURIComponent(id)}`
  return {
    consultar: (id: string): Observable<EstadoDeAnulacion> => http.get<EstadoDeAnulacion>(`${de(id)}/anulacion`),
    proponer: (id: string, motivo: string): Observable<EstadoDeAnulacion> => http.post<EstadoDeAnulacion>(`${de(id)}/anulacion/propuesta`, { motivo: motivo.trim() }),
    confirmar: (id: string, propuestaId: string, evidenciaMfa: string): Observable<EstadoDeAnulacion> => http.post<EstadoDeAnulacion>(`${de(id)}/anulacion/confirmacion`, { propuestaId, evidenciaMfa }),
    rechazar: (id: string, propuestaId: string): Observable<EstadoDeAnulacion> => http.post<EstadoDeAnulacion>(`${de(id)}/anulacion/rechazo`, { propuestaId }),
  }
}

const E = textosAnulacion.errores
const POR_CODIGO: Readonly<Record<string, string>> = {
  'AP-CU25-22': E.terminado,
  'AP-CU25-23': E.dinero,
  'AP-CU25-24': E.propio,
  'AP-CU25-25': E.mismaPersona,
  'AP-CU25-26': E.yaDecidida,
  'AP-CU25-27': E.pendiente,
}

/** Lo que dice garantia cuando la evidencia no vale: como los de identidad (`AP-CU04`), va al campo del código. */
const SIN_SEGUNDO_FACTOR = 'AP-CU25-28'

/** El rechazo en palabras de la pantalla, nunca el texto crudo. `releer`: lo que se ve ya no es lo que hay. */
export function rechazoDeAnulacion(e: ErrorTraducido): { mensaje: string; releer: boolean; campo?: 'motivo' | 'codigo' } {
  if (e.codigo === SIN_SEGUNDO_FACTOR) return { mensaje: E.segundoFactor, releer: false, campo: 'codigo' }
  if (e.codigo?.startsWith('AP-CU04')) return { mensaje: e.mensaje, releer: false, campo: 'codigo' }
  const conocido = POR_CODIGO[e.codigo ?? '']
  if (conocido) return { mensaje: conocido, releer: true }
  if (e.estado === 403) return { mensaje: E.sinPermiso, releer: false }
  if (e.estado === 400) return { mensaje: E.motivo, releer: false, campo: 'motivo' }
  return { mensaje: e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : E.generico, releer: false }
}
