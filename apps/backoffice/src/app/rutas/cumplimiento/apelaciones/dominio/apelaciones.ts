import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, map } from 'rxjs'
import type { EntradaResolucionApelacion, PaginaDeApelacionesPendientes, ResumenDeApelacionPendiente, SalidaResolucionApelacion, VistaDeApelacion } from 'clientes/angular/garantia'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'
import type { RechazoDeResolucion, Tramite } from '../../descargos/dominio/descargos'
import { diaEnLaPaz } from '../../descargos/dominio/sin-aviso'
import { textosApelaciones } from '../textos'

/**
 * CU-25 · Cumplimiento resuelve una apelación (`garantia.yaml` 5.3.0): la cola (`listarApelacionesPendientes`), el caso
 * (`consultarExpediente`) y la decisión (`resolverApelacion`). Quién puede decidir lo hace cumplir el servidor (AP-CU25-05,
 * AP-CU25-09 y el disparador de la base); `impedimento` solo permite decirlo antes de que la persona escriba.
 */
export type { ResumenDeApelacionPendiente, VistaDeApelacion }

export function cargadorDeApelaciones(): CargadorDePagina<ResumenDeApelacionPendiente> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/incumplimientos/apelaciones`
  return async ({ pagina, tamano }) => {
    const r = await firstValueFrom(http.get<PaginaDeApelacionesPendientes>(url, { params: { pagina, limite: tamano } }))
    return { filas: [...r.items], total: r.total }
  }
}

/** Se resuelve mientras nadie la haya decidido; después es historial. */
export const estaAbierta = (estado: string): boolean => estado === 'PRESENTADA' || estado === 'ADMITIDA' || estado === 'EN_REVISION'

/** Días de calendario, en La Paz, hasta el plazo; `null` si ya venció (cuenta el instante, no el día). */
export function diasHasta(plazo: string, ahora: number): number | null {
  const fin = new Date(plazo).getTime()
  return fin < ahora ? null : diaEnLaPaz(fin) - diaEnLaPaz(ahora)
}

const E = textosApelaciones.errores
/** El rechazo del servidor en palabras de la pantalla, nunca el texto crudo. */
export function rechazoDeApelacion(e: ErrorTraducido): RechazoDeResolucion {
  if (e.codigo === 'AP-CU25-09') return { mensaje: E.mismaPersona }
  if (e.codigo === 'AP-CU25-05') return { mensaje: E.imputado }
  if (e.codigo === 'AP-CU25-10' || e.estado === 409) return { mensaje: E.yaResuelta }
  if (e.codigo === 'AP-CU25-02' || e.estado === 404) return { mensaje: E.noDisponible }
  if (e.estado === 403) return { mensaje: E.sinPermiso }
  if (e.estado === 400) return { mensaje: E.resolucionServidor, campo: 'resolucion' }
  return { mensaje: e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : E.generico }
}

export function crearTramiteDeApelacion(): Tramite {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    textos: textosApelaciones.resolver,
    errores: E,
    resolver: (id, decision, motivo) => {
      const cuerpo: EntradaResolucionApelacion = { aceptada: decision === 'ACEPTAR', resolucion: motivo.trim() }
      return http
        .post<SalidaResolucionApelacion>(`${gateway}/incumplimientos/${encodeURIComponent(id)}/descargo/apelacion/resolucion`, cuerpo)
        .pipe(map((s) => textosApelaciones.resolver.hecho[s.estado]))
    },
    rechazo: rechazoDeApelacion,
  }
}
