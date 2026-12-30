import { HttpClient, httpResource } from '@angular/common/http'
import { PendingTasks, inject, signal } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { lotesPorCursor, traducirError } from '../../publicidad/dominio/lotes-por-cursor'
import type { CambioDeEnlace } from 'clientes/angular/publicidad/model/cambioDeEnlace'
import type { Enlace } from 'clientes/angular/publicidad/model/enlace'
import { SituacionDeEnlace } from 'clientes/angular/publicidad/model/situacionDeEnlace'
import type { EntradaDatosDeEnlace } from 'clientes/angular/publicidad/model/entradaDatosDeEnlace'
import type { EntradaDecisionDeDestino } from 'clientes/angular/publicidad/model/entradaDecisionDeDestino'
import type { EntradaDestinoDeEnlace } from 'clientes/angular/publicidad/model/entradaDestinoDeEnlace'
import type { EntradaEnlace } from 'clientes/angular/publicidad/model/entradaEnlace'
import type { EntradaEstadoDeEnlace } from 'clientes/angular/publicidad/model/entradaEstadoDeEnlace'
import type { PaginaDeHistorialDeEnlace } from 'clientes/angular/publicidad/model/paginaDeHistorialDeEnlace'
import { textosEnlaces } from '../textos'

/** CU-185 · Enlaces cortos, contra `publicidad.yaml` 2.1.0. Ninguna vista toca `HttpClient`: todo pasa por acá. */
export type { CambioDeEnlace, Enlace }

export const SITUACIONES = Object.values(SituacionDeEnlace)

export function lotesDeEnlaces() {
  return lotesPorCursor<Enlace>('/enlaces', (filtros, params) => {
    const conSituacion = filtros['situacion'] ? params.set('situacion', filtros['situacion']) : params
    return filtros['pendiente'] === 'si' ? conSituacion.set('porAprobar', true) : conSituacion
  })
}

export function recursoDeEnlace(id: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<Enlace>(() => `${gateway}/enlaces/${encodeURIComponent(id())}`)
}

export function accionesDeEnlace() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const contexto = () => ({ context: contextoIdempotente() })
  return {
    crear: (e: EntradaEnlace) => firstValueFrom(http.post<Enlace>(`${gateway}/enlaces`, e, contexto())),
    editar: (id: string, e: EntradaDatosDeEnlace) => firstValueFrom(http.put<Enlace>(`${gateway}/enlaces/${encodeURIComponent(id)}`, e, contexto())),
    proponerDestino: (id: string, e: EntradaDestinoDeEnlace) => firstValueFrom(http.post<Enlace>(`${gateway}/enlaces/${encodeURIComponent(id)}/destinos`, e, contexto())),
    decidir: (id: string, propuestaId: string, e: EntradaDecisionDeDestino) =>
      firstValueFrom(http.post<Enlace>(`${gateway}/enlaces/${encodeURIComponent(id)}/destinos/${encodeURIComponent(propuestaId)}/decision`, e, contexto())),
    cambiarEstado: (id: string, e: EntradaEstadoDeEnlace) => firstValueFrom(http.post<Enlace>(`${gateway}/enlaces/${encodeURIComponent(id)}/estado`, e, contexto())),
  }
}

/** El historial de un enlace, de a 25, lo último primero. «Ver anteriores» usa el cursor que devolvió la página previa. */
export function historialDeEnlace() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const tareas = inject(PendingTasks)
  const filas = signal<CambioDeEnlace[]>([])
  const cargando = signal(false)
  const error = signal<ErrorTraducido | null>(null)
  const cursor = signal<Record<string, string> | null>(null)
  let consulta = 0

  async function pedir(id: string, desde: Record<string, string> | null): Promise<void> {
    const mia = ++consulta
    cargando.set(true)
    error.set(null)
    try {
      const p = await firstValueFrom(http.get<PaginaDeHistorialDeEnlace>(`${gateway}/enlaces/${encodeURIComponent(id)}/historial`, { params: { limite: 25, ...desde } }))
      if (mia !== consulta) return
      filas.update((previas) => (desde ? [...previas, ...p.items] : p.items))
      cursor.set(p.proximoFecha && p.proximoId ? { despuesDeFecha: p.proximoFecha, despuesDeId: p.proximoId } : null)
    } catch (e) {
      if (mia === consulta) error.set(traducirError(e))
    } finally {
      if (mia === consulta) cargando.set(false)
    }
  }

  return {
    filas: filas.asReadonly(),
    cargando: cargando.asReadonly(),
    error: error.asReadonly(),
    hayMas: () => cursor() !== null,
    cargar: (id: string) => void tareas.run(() => pedir(id, null)),
    mas: (id: string) => void tareas.run(() => pedir(id, cursor())),
  }
}

/** Un rechazo del servidor repartido por campo; lo que no es de un campo queda en `general`. */
export type RechazoDeEnlace = { destino?: string; vence?: string; motivo?: string; general?: ErrorTraducido }

export function repartirRechazo(e: unknown): RechazoDeEnlace {
  const t = traducirError(e)
  if (t.codigo === 'AP-CU185-01') return { destino: (t.razon && textosEnlaces.razones[t.razon]) || t.mensaje }
  if (t.codigo === 'AP-CU185-07') return { vence: textosEnlaces.diaPasado }
  if (t.codigo === 'AP-CU185-05') return { motivo: textosEnlaces.motivoObligatorio }
  return { general: t }
}

const HORAS_DE_LA_PAZ = 4
const UN_DIA = 24 * 60 * 60 * 1000

/** «2026-12-31» → el instante en que ese día termina en La Paz: la persona elige el último día que funciona. */
export function finDelDia(dia: string): string | null {
  if (!dia) return null
  return new Date(Date.parse(`${dia}T00:00:00Z`) + UN_DIA + HORAS_DE_LA_PAZ * 60 * 60 * 1000).toISOString()
}

/** La vuelta: el último día de La Paz en que el enlace todavía abre. */
export function ultimoDia(venceEn: string | null | undefined): string {
  if (!venceEn) return ''
  return new Date(Date.parse(venceEn) - 1 - HORAS_DE_LA_PAZ * 60 * 60 * 1000).toISOString().slice(0, 10)
}
