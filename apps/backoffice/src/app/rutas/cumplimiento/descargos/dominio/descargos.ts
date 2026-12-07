import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import type {
  EntradaResolucionDescargo,
  PaginaDeDescargosPendientes,
  ResumenDeDescargoPendiente,
  SalidaResolucionDescargo,
  VistaDeExpediente,
} from 'clientes/angular/garantia'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'
import { textosDescargos } from '../textos'

/**
 * P-12 · Cumplimiento resuelve un descargo (`garantia.yaml` 1.6.0): la cola de pendientes (`listarDescargosPendientes`,
 * página + límite), el expediente con su descargo y su evidencia por referencia (`consultarExpediente`) y la resolución
 * (`resolverDescargo`, `INCUMPLIMIENTO_RESOLVER`). Resolver sin haber leído el argumento y la evidencia decide a ciegas
 * (regla 91.4), por eso la pantalla de resolución solo existe sobre el expediente leído.
 *
 * R14-03 (abierta, no se inventa): la resolución no exige step-up v2 porque `identidad.yaml` no tiene un acto para ella.
 */
export type { EntradaResolucionDescargo, ResumenDeDescargoPendiente, SalidaResolucionDescargo, VistaDeExpediente }

/** `resolucion` del contrato: `maxLength: 400`. */
export const MAX_RESOLUCION = 400
export type CampoDeResolucion = 'decision' | 'resolucion'
export type DecisionDeDescargo = 'ACEPTAR' | 'RECHAZAR'

/** Todo lo que el contrato rechazaría, campo por campo, dicho antes de enviar (vacío si la entrada cumple). */
export function problemasDeResolucion(decision: string | null, resolucion: string): CampoDeResolucion[] {
  const largo = resolucion.trim().length
  return [...(decision === 'ACEPTAR' || decision === 'RECHAZAR' ? [] : ['decision' as const]), ...(largo < 1 || largo > MAX_RESOLUCION ? ['resolucion' as const] : [])]
}

/** El cuerpo del contrato: `aceptado` + `resolucion` (el revisor es la sesión, no hay campo para elegirlo). */
export const cuerpoDeResolucion = (decision: DecisionDeDescargo, resolucion: string): EntradaResolucionDescargo => ({ aceptado: decision === 'ACEPTAR', resolucion: resolucion.trim() })

/** El descargo se puede resolver mientras esté presentado o en análisis; después es historial. */
export const sePuedeResolver = (estadoDelDescargo: string): boolean => estadoDelDescargo === 'PRESENTADO' || estadoDelDescargo === 'EN_ANALISIS'

export function cargadorDeDescargos(): CargadorDePagina<ResumenDeDescargoPendiente> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/incumplimientos`
  return async ({ pagina, tamano }) => {
    const r = await firstValueFrom(http.get<PaginaDeDescargosPendientes>(url, { params: { pagina, limite: tamano } }))
    return { filas: [...r.items], total: r.total }
  }
}

export function crearConsultarExpediente(): (expedienteId: string) => Observable<VistaDeExpediente> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id) => http.get<VistaDeExpediente>(`${gateway}/incumplimientos/${encodeURIComponent(id)}`)
}

export function crearResolverDescargo(): (expedienteId: string, entrada: EntradaResolucionDescargo) => Observable<SalidaResolucionDescargo> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (id, entrada) => http.post<SalidaResolucionDescargo>(`${gateway}/incumplimientos/${encodeURIComponent(id)}/descargo/resolucion`, entrada)
}

/**
 * Lo que el participante adjuntó, una referencia por renglón. `evidenciasJson` es texto libre del participante: se lee
 * con tolerancia (si no es una lista, no hay referencias que mostrar) y nunca se interpreta como HTML ni como enlace.
 */
export function referenciasDelDescargo(evidenciasJson: string): string[] {
  try {
    const dato: unknown = JSON.parse(evidenciasJson)
    return Array.isArray(dato) ? dato.map((x) => (typeof x === 'string' ? x : JSON.stringify(x))).filter((x) => x.trim() !== '') : []
  } catch {
    return []
  }
}

export type RechazoDeResolucion = { mensaje: string; campo?: CampoDeResolucion }

const E = textosDescargos.errores
/** El rechazo del servidor en palabras de la pantalla, nunca el texto crudo; un 400 es del único texto libre (regla 95.3). */
export function rechazoDeResolucion(e: ErrorTraducido): RechazoDeResolucion {
  if (e.codigo === 'AP-CU25-05') return { mensaje: E.imputado }
  if (e.codigo === 'AP-CU25-02' || e.estado === 404 || e.estado === 409) return { mensaje: E.yaResuelto }
  if (e.estado === 403) return { mensaje: E.sinPermiso }
  if (e.estado === 400) return { mensaje: E.resolucionServidor, campo: 'resolucion' }
  return { mensaje: e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : E.generico }
}
