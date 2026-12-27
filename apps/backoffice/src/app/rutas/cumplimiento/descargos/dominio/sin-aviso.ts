import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import type { ExpedienteSinAviso, PaginaDeExpedientesSinAviso, SalidaAviso } from 'clientes/angular/garantia'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'
import { textosSinAviso } from '../textos-sin-aviso'

/**
 * R-GAR-21 (garantia 5.1): expedientes vencidos con la cuenta anterior a los que nunca les constó el aviso. No quedan firmes
 * ni se ejecutan solos (regla 91.4): una persona pide avisar de nuevo y el plazo corre entero desde que el aviso se guarda.
 */
export type { ExpedienteSinAviso, SalidaAviso }

export function cargadorSinAviso(): CargadorDePagina<ExpedienteSinAviso> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/incumplimientos/sin-aviso`
  return async ({ pagina, tamano }) => {
    const r = await firstValueFrom(http.get<PaginaDeExpedientesSinAviso>(url, { params: { pagina, limite: tamano } }))
    return { filas: [...r.items], total: r.total }
  }
}

/** El servidor lo publica una vez por día y expediente: reintentar tras un corte no avisa dos veces. */
export function crearAvisarDeNuevo(): (expedienteId: string) => Observable<SalidaAviso> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id) => http.post<SalidaAviso>(`${gateway}/incumplimientos/${encodeURIComponent(id)}/aviso`, null)
}

const DIA = 24 * 60 * 60 * 1000
export const diaEnLaPaz = (ms: number) => Math.floor((ms - 4 * 60 * 60 * 1000) / DIA)
/** Días de calendario, en La Paz, desde que falta el aviso. */
export const diasSinAviso = (desde: string, ahora: number): number => Math.max(0, diaEnLaPaz(ahora) - diaEnLaPaz(new Date(desde).getTime()))

const E = textosSinAviso.errores
/** El rechazo en palabras de la pantalla, nunca el texto crudo del servidor. */
export function rechazoDelAviso(e: ErrorTraducido): string {
  if (e.codigo === 'AP-CU25-14' || e.estado === 404) return E.yaNoFalta
  if (e.codigo === 'AP-CU25-15') return E.frenado
  if (e.codigo === 'AP-CU25-05') return E.imputado
  if (e.estado === 403) return E.sinPermiso
  return e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : E.generico
}
