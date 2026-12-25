import { httpResource } from '@angular/common/http'
import { computed, inject, type Signal } from '@angular/core'
import type { AtrasoDelGrupoTrabado, GrupoTrabado, PaginaDeGruposTrabados, VistaPreviaDeDisolucion } from 'clientes/angular/garantia'
import { GATEWAY } from '../../../../nucleo/gateway'
import { Sesion } from '../../../../nucleo/sesion'
import { gruposDeBackoffice } from '../../../grupos/dominio/consulta-de-grupos'

/**
 * CU-66 y CU-67 · solo lectura contra `garantia.yaml` 6.0.0: `listarGruposTrabados` (PARTICIPANTES_LEER) y
 * `verVistaPreviaDeDisolucion` (BILLETERA_VER_TERCEROS), que calcula y no guarda. No hay acciones: ejecutar un reemplazo y
 * disolver están apagados en el servidor.
 */
export type { AtrasoDelGrupoTrabado, GrupoTrabado, PaginaDeGruposTrabados, VistaPreviaDeDisolucion }
export const POR_PAGINA = 20

export function recursoDeGruposTrabados(pagina: Signal<number>) {
  const url = `${inject(GATEWAY)}/garantia/grupos-trabados`
  return httpResource<PaginaDeGruposTrabados>(() => ({ url, params: { pagina: pagina(), limite: POR_PAGINA } }))
}

export function recursoDeVistaPrevia(grupoId: Signal<string>) {
  const base = `${inject(GATEWAY)}/garantia/grupos`
  return httpResource<VistaPreviaDeDisolucion>(() => `${base}/${encodeURIComponent(grupoId())}/disolucion/vista-previa`)
}

/** El nombre lo sabe `grupos`, y solo se lo da a quien puede consultarlos: a los demás se les muestra el identificador. */
export function nombresDeGrupos(): Signal<ReadonlyMap<string, string>> {
  const sesion = inject(Sesion)
  if (!sesion.puede('ADMIN_PLATAFORMA') && !sesion.puede('AUDITORIA_LEER')) return computed(() => new Map())
  const grupos = gruposDeBackoffice(computed(() => ''))
  return computed(() => new Map((grupos.hasValue() ? (grupos.value() ?? []) : []).map((g) => [g.grupoId, `${g.nombre} · ${g.codigo}`])))
}
