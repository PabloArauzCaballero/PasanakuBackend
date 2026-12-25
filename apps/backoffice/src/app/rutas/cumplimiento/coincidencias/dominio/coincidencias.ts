import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { CoincidenciaDeSocio, PaginaDeCoincidencias } from 'clientes/angular/publicidad'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import { cargadorPorCursor } from '../../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../../nucleo/tabla/tipos'
import type { ExpedienteDeSocio } from '../../../publicidad/socios/dominio/tipos'
import { textosCoincidencias, type DatoPedido } from '../textos'

/**
 * CU-143 paso 6a · el oficial de cumplimiento resuelve una coincidencia en listas de un negocio, o lo libera si ya estaba confirmada. Los nombres los tiene
 * publicidad (`/socios/coincidencias`); la decisión se toma en cumplimiento (`resolverCribado`, `pedirDatosDeCribado`, `liberarCribado`), que
 * vuelve a comprobar que quien decide no haya cargado ni enviado el expediente.
 */
export type { CoincidenciaDeSocio, DatoPedido }
export type EstadoDeCoincidencia = `${CoincidenciaDeSocio['estado']}`
export const TONO_DE_ESTADO: Record<EstadoDeCoincidencia, Tono> = { POR_RESOLVER: 'aviso', ESPERA_DATOS: 'info', CONFIRMADA: 'error', POR_ACLARAR: 'error' }
/** Confirmada, o confirmada sin un control que la respalde: el negocio está frenado y solo queda liberarlo. */
export const frena = (e: EstadoDeCoincidencia) => e === 'CONFIRMADA' || e === 'POR_ACLARAR'
export type Decision = 'DESCARTADA' | 'CONFIRMADA' | 'PEDIR_DATOS' | 'LIBERAR'
export type Borrador = { decision: Decision | null; fundamento: string; evidencia: string; datos: ReadonlySet<DatoPedido> }
export type CampoDeDecision = 'decision' | 'fundamento' | 'evidencia' | 'datos'

export const DATOS: readonly DatoPedido[] = ['DOCUMENTO_DE_IDENTIDAD', 'FECHA_DE_NACIMIENTO', 'DOMICILIO', 'CONSTITUCION', 'ACTIVIDAD']
export const LARGO = { fundamento: { min: 10, max: 1000 }, evidencia: { min: 5, max: 500 } } as const
export const DECISIONES = ['DESCARTADA', 'CONFIRMADA', 'PEDIR_DATOS'] as const satisfies readonly Decision[]
export const BORRADOR: Borrador = { decision: null, fundamento: '', evidencia: '', datos: new Set() }

/** Lo que el contrato rechazaría, campo por campo, dicho antes de enviar. */
export function problemasDe(b: Borrador): CampoDeDecision[] {
  const largo = (campo: 'fundamento' | 'evidencia') => {
    const n = b[campo].trim().length
    return n < LARGO[campo].min || n > LARGO[campo].max
  }
  return [
    ...(b.decision ? [] : ['decision' as const]),
    ...(b.decision === 'PEDIR_DATOS' && b.datos.size === 0 ? ['datos' as const] : []),
    ...(largo('fundamento') ? ['fundamento' as const] : []),
    ...(b.decision !== 'PEDIR_DATOS' && largo('evidencia') ? ['evidencia' as const] : []),
  ]
}

export function cargadorDeCoincidencias(): CargadorDePagina<CoincidenciaDeSocio> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/socios/coincidencias`
  return cargadorPorCursor<CoincidenciaDeSocio, string>(async ({ limite, cursor, filtros }) => {
    const r = await firstValueFrom(http.get<PaginaDeCoincidencias>(url, { params: { limite, ...(filtros['frenan'] ? { frenan: true } : {}), ...(cursor ? { cursor } : {}) } }))
    return { items: [...r.items], siguiente: r.proximoCursor ?? null }
  })
}

export function accionesDeCoincidencia() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const id = encodeURIComponent
  return {
    ver: (cribadoId: string) => firstValueFrom(http.get<CoincidenciaDeSocio>(`${gateway}/socios/coincidencias/${id(cribadoId)}`)),
    /** El alta del negocio, para mirarla junto a la coincidencia. */
    verExpediente: (socioId: string) => firstValueFrom(http.get<ExpedienteDeSocio>(`${gateway}/socios/expedientes/${id(socioId)}`)),
    decidir: (cribadoId: string, b: Borrador): Promise<unknown> => {
      const fundamento = b.fundamento.trim()
      const context = contextoIdempotente()
      if (b.decision === 'PEDIR_DATOS')
        return firstValueFrom(http.post(`${gateway}/cribados/${id(cribadoId)}/pedidos-de-datos`, { datos: DATOS.filter((d) => b.datos.has(d)), fundamento }, { context }))
      if (b.decision === 'LIBERAR') return firstValueFrom(http.post(`${gateway}/cribados/${id(cribadoId)}/liberacion`, { fundamento, evidencia: b.evidencia.trim() }, { context }))
      return firstValueFrom(http.post(`${gateway}/cribados/${id(cribadoId)}/resolucion`, { decision: b.decision, fundamento, evidencia: b.evidencia.trim() }, { context }))
    },
  }
}

const E = textosCoincidencias.errores
/** El rechazo del servidor en palabras de la pantalla; sin respuesta no es «no pasó». */
export function rechazoDe(e: ErrorTraducido): string {
  if (e.codigo === 'AP-CU143-15') return E.intervine
  if (e.codigo === 'AP-CU143-16') return E.yaLiberada
  if (e.codigo === 'AP-CU143-10' || e.codigo === 'AP-CU143-11' || e.estado === 404) return E.yaResuelta
  if (e.estado === 503) return E.noSePudo
  if (e.estado === 403) return E.sinPermiso
  return e.sinConexion || e.tiempoAgotado ? E.sinConfirmar : e.mensaje
}
