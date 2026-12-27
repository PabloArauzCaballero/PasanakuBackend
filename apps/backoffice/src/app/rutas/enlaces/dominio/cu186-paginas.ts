import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { lotesPorCursor } from '../../publicidad/dominio/lotes-por-cursor'
import type { Aperturas } from 'clientes/angular/publicidad/model/aperturas'
import type { BloqueDePagina } from 'clientes/angular/publicidad/model/bloqueDePagina'
import type { EntradaDecisionDeVersion } from 'clientes/angular/publicidad/model/entradaDecisionDeVersion'
import type { ListaDeVersiones } from 'clientes/angular/publicidad/model/listaDeVersiones'
import type { PaginaPublicable } from 'clientes/angular/publicidad/model/paginaPublicable'
import type { ResumenDePagina } from 'clientes/angular/publicidad/model/resumenDePagina'
import type { VersionDePagina } from 'clientes/angular/publicidad/model/versionDePagina'

/** CU-186 y CU-187 · Páginas de enlaces y aperturas, contra `publicidad.yaml` 5.8.0. */
export type { Aperturas, BloqueDePagina, PaginaPublicable, ResumenDePagina, VersionDePagina }

export function lotesDePaginas() {
  return lotesPorCursor<ResumenDePagina>('/paginas-de-enlaces', (filtros, params) =>
    filtros['pendiente'] === 'si' ? params.set('porAprobar', true) : params,
  )
}

const ruta = (gateway: string, id: string) => `${gateway}/paginas-de-enlaces/${encodeURIComponent(id)}`

export function recursoDePagina(id: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaPublicable>(() => ruta(gateway, id()))
}

/** Las versiones, de la más nueva a la más vieja. `version` cambia con cada guardado y hace pedirlas de nuevo. */
export function recursoDeVersiones(id: () => string, version: () => number) {
  const gateway = inject(GATEWAY)
  return httpResource<ListaDeVersiones>(() => ({ url: `${ruta(gateway, id())}/versiones`, params: { limite: 25, v: version() } }))
}

/** Aperturas por día de un enlace o de una página (los últimos 30). */
export function recursoDeAperturas(recurso: () => 'enlaces' | 'paginas-de-enlaces', id: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<Aperturas>(() => {
    const de = encodeURIComponent(id())
    return recurso() === 'enlaces' ? `${gateway}/enlaces/${de}/estadisticas` : `${gateway}/paginas-de-enlaces/${de}/estadisticas`
  })
}

export function accionesDePagina() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const contexto = () => ({ context: contextoIdempotente() })
  const deVersion = (id: string, versionId: string) => `${ruta(gateway, id)}/versiones/${encodeURIComponent(versionId)}`
  return {
    crear: (nombre: string) => firstValueFrom(http.post<PaginaPublicable>(`${gateway}/paginas-de-enlaces`, { nombre }, contexto())),
    guardar: (id: string, nombre: string, bloques: BloqueDePagina[], version: number) =>
      firstValueFrom(http.put<PaginaPublicable>(`${gateway}/paginas-de-enlaces/${encodeURIComponent(id)}`, { nombre, bloques, version }, contexto())),
    publicar: (id: string, version: number) => firstValueFrom(http.post<PaginaPublicable>(`${ruta(gateway, id)}/publicacion`, { version }, contexto())),
    decidir: (id: string, versionId: string, e: EntradaDecisionDeVersion) =>
      firstValueFrom(http.post<PaginaPublicable>(`${deVersion(id, versionId)}/decision`, e, contexto())),
    restaurar: (id: string, versionId: string, version: number) =>
      firstValueFrom(http.post<PaginaPublicable>(`${deVersion(id, versionId)}/restauracion`, { version }, contexto())),
  }
}
