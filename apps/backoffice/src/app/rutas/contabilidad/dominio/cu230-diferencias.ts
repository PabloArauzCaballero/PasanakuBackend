import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import type { CasoContable } from 'clientes/angular/nucleo-financiero/model/casoContable'
import type { ControlDelLibro } from 'clientes/angular/nucleo-financiero/model/controlDelLibro'
import type { PaginaDeCasosContables } from 'clientes/angular/nucleo-financiero/model/paginaDeCasosContables'
import type { ResultadoDeComparacion } from 'clientes/angular/nucleo-financiero/model/resultadoDeComparacion'
import type { SalidaControlContable } from 'clientes/angular/nucleo-financiero/model/salidaControlContable'
import { GATEWAY } from '../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { aPaginaPorCursor, type CursorErp } from './contrato-erp'

export type { CasoContable, ControlDelLibro, ResultadoDeComparacion }

/**
 * CU-230 · el control diario del libro contable y sus casos (`nucleo-financiero.yaml`). La pantalla no calcula ninguna diferencia:
 * muestra lo que comparó el servidor. Quién puede explicar o cerrar lo decide el servidor; acá solo se anticipa el motivo.
 */
export type PasoDelCaso = 'explicar' | 'devolver' | 'cerrar'

export function crearLecturaDelControl(): () => Promise<ControlDelLibro | null> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/contabilidad/control-diario`
  return async () => (await firstValueFrom(http.get<SalidaControlContable>(url))).control ?? null
}

/** `GET /contabilidad/casos` por cursor. El único filtro del contrato es `soloSinCerrar`. */
export function cargadorDeCasos(): CargadorDePagina<CasoContable> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/contabilidad/casos`
  return cargadorPorCursor<CasoContable, CursorErp>(async ({ limite, cursor, filtros }) => {
    const params: Record<string, string | number> = { limite, soloSinCerrar: filtros['ver'] === 'SIN_CERRAR' ? 'true' : 'false' }
    if (cursor) Object.assign(params, cursor)
    return aPaginaPorCursor(await firstValueFrom(http.get<PaginaDeCasosContables>(url, { params })))
  })
}

export function crearPasoDelCaso(): (casoId: string, paso: PasoDelCaso, nota: string) => Observable<void> {
  const http = inject(HttpClient)
  const casos = `${inject(GATEWAY)}/contabilidad/casos`
  return (casoId, paso, nota) => {
    if (paso === 'explicar') return http.post<void>(`${casos}/${casoId}/explicacion`, { explicacion: nota })
    if (paso === 'devolver') return http.post<void>(`${casos}/${casoId}/devolucion`, { motivo: nota })
    return http.post<void>(`${casos}/${casoId}/cierre`, null)
  }
}

export type Quien = { sujeto: string | null; puede: (permiso: string) => boolean }

/** Los pasos que esta persona puede intentar, o por qué ninguno. */
export function pasosPosibles(caso: CasoContable, quien: Quien): { pasos: readonly PasoDelCaso[]; motivo?: 'cerrado' | 'sinPermiso' | 'mismaPersona' } {
  if (caso.estado === 'CERRADO') return { pasos: [], motivo: 'cerrado' }
  if (caso.estado === 'ABIERTO') {
    return quien.puede('CONTABILIDAD_CASOS_EXPLICAR') ? { pasos: ['explicar'] } : { pasos: [], motivo: 'sinPermiso' }
  }
  if (!quien.puede('CONTABILIDAD_CASOS_RESOLVER')) return { pasos: [], motivo: 'sinPermiso' }
  if (caso.explicadoPor && caso.explicadoPor === quien.sujeto) return { pasos: [], motivo: 'mismaPersona' }
  return { pasos: ['cerrar', 'devolver'] }
}
