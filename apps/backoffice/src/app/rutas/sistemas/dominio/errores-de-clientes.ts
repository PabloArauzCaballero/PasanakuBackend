import { HttpClient, httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { EntradaCambiarEstadoDeError, ErrorDeClienteAgrupado, FichaDeErrorDeCliente, PaginaDeErroresDeCliente } from 'clientes/angular/auditoria'
import { firstValueFrom } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/** Cuántos se traen: los más recientes. La pantalla filtra y pagina sobre ellos; si hay más, lo dice. */
export const TOPE_DE_ERRORES = 100

// Por texto, con import solo de tipos (mismo motivo que `salud-de-servicios.ts`).
export type EstadoDeError = 'NUEVO' | 'EN_CURSO' | 'RESUELTO' | 'REAPARECIO'
export const ESTADO: Readonly<Record<EstadoDeError, { texto: string; tono: Tono }>> = {
  NUEVO: { texto: 'Nuevo', tono: 'aviso' },
  EN_CURSO: { texto: 'En curso', tono: 'info' },
  RESUELTO: { texto: 'Resuelto', tono: 'ok' },
  REAPARECIO: { texto: 'Reapareció', tono: 'error' },
}
const SUPERFICIE: Readonly<Record<string, string>> = { APP_ANDROID: 'App Android', APP_IOS: 'App iPhone', APP_WEB: 'App web', BACKOFFICE: 'Backoffice', SITIO: 'Sitio público' }

/** Los mismos cambios que admite el servidor (`EstadoDeError`, CU-190). A «Reapareció» solo lo pone el sistema. */
export const CAMBIOS: Readonly<Record<EstadoDeError, readonly { hacia: EstadoDeError; texto: string }[]>> = {
  NUEVO: [{ hacia: 'EN_CURSO', texto: 'Tomar' }, { hacia: 'RESUELTO', texto: 'Marcar resuelto' }],
  REAPARECIO: [{ hacia: 'EN_CURSO', texto: 'Tomar' }, { hacia: 'RESUELTO', texto: 'Marcar resuelto' }],
  EN_CURSO: [{ hacia: 'RESUELTO', texto: 'Marcar resuelto' }],
  RESUELTO: [{ hacia: 'EN_CURSO', texto: 'Reabrir' }],
}

export type FilaDeError = {
  id: string
  tipo: string
  pantalla: string
  superficie: string
  estado: EstadoDeError
  veces: string
  vecesN: number
  sesiones: string
  sesionesN: number
  version: string
  ultimaVez: string
  ultimaVezIso: string
}

const n = (v: number) => v.toLocaleString('es-BO')

export function filaDeError(e: ErrorDeClienteAgrupado): FilaDeError {
  return {
    id: e.id,
    tipo: e.codigo ? `${e.tipo} · ${e.codigo}` : e.tipo,
    pantalla: e.pantalla,
    superficie: SUPERFICIE[e.superficie] ?? e.superficie,
    estado: e.estado as EstadoDeError,
    veces: n(e.veces),
    vecesN: e.veces,
    sesiones: n(e.sesiones),
    sesionesN: e.sesiones,
    version: e.ultimaVersion,
    ultimaVez: formatearFecha(e.ultimaVezEn, false),
    ultimaVezIso: e.ultimaVezEn,
  }
}

export function recursoErrores() {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDeErroresDeCliente>(() => `${gateway}/plataforma/errores-de-cliente?limite=${TOPE_DE_ERRORES}`)
}

export function recursoFichaDeError(id: Signal<string>) {
  const gateway = inject(GATEWAY)
  return httpResource<FichaDeErrorDeCliente>(() => `${gateway}/plataforma/errores-de-cliente/${encodeURIComponent(id())}`)
}

/** `cambio`: el error ya está en otro estado y hay que volver a leerlo. Lo demás es lo que pide `ap-error-de-envio`. */
export type RechazoDeCambio = Pick<Partial<ErrorTraducido>, 'trazaId' | 'estado' | 'sinConexion'> & { mensaje: string; cambio?: boolean }

export function rechazoDeCambio(e: unknown): RechazoDeCambio {
  const t = (e ?? {}) as Partial<ErrorTraducido>
  // `estado` y `sinConexion` van siempre: con ellos el aviso distingue «no pasó» de «pudo haber pasado».
  const base = { trazaId: t.trazaId, estado: t.estado, sinConexion: t.sinConexion }
  if (t.codigo === 'AP-CU190-02') return { ...base, mensaje: 'Este error cambió de estado mientras lo mirabas. Ya lo actualizamos; tu nota sigue acá.', cambio: true }
  if (t.codigo === 'AP-CU190-01') return { ...base, mensaje: 'Ese cambio ya no corresponde. Ya actualizamos el error.', cambio: true }
  if (t.estado === 403) return { ...base, mensaje: 'Podés ver los errores, pero no cambiar su estado. Pedí el permiso para gestionar incidentes.' }
  return { ...base, mensaje: typeof t.mensaje === 'string' ? t.mensaje : 'No se pudo guardar. Probá de nuevo.' }
}

export function atencionDeErrores() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    cambiar: (id: string, entrada: EntradaCambiarEstadoDeError) =>
      firstValueFrom(http.post<FichaDeErrorDeCliente>(`${gateway}/plataforma/errores-de-cliente/${encodeURIComponent(id)}/estado`, entrada, { context: contextoIdempotente(`error:${id}:${entrada.desde}:${entrada.hacia}`) })),
  }
}
