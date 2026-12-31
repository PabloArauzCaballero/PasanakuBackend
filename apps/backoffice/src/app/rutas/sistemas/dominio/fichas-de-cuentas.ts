import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/** CU-08 · la ficha de una cuenta interna entre dos personas. Los tipos son los de `identidad.yaml`. */
export type CuentaSinFicha = { usuarioId: string; nombre: string; roles: string[] }
export type SolicitudDeFicha = { id: string; usuarioId: string; usuarioNombre?: string | null; departamento: string; cargo: string; motivo: string; estado: string; pedidaPorNombre?: string | null }
export type TableroDeFichas = { sinFicha: CuentaSinFicha[]; pendientes: SolicitudDeFicha[] }

export function tableroDeFichas() {
  const gateway = inject(GATEWAY)
  return httpResource<TableroDeFichas>(() => `${gateway}/usuarios-internos/fichas-pendientes`)
}

export function accionesDeFichas() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const post = (ruta: string, cuerpo: object): Observable<SolicitudDeFicha> => http.post<SolicitudDeFicha>(`${gateway}${ruta}`, cuerpo, { context: contextoIdempotente() })
  return {
    pedir: (usuarioId: string, entrada: { departamento: string; cargo: string; motivo: string; evidenciaMfa: string }) => post(`/usuarios-internos/${encodeURIComponent(usuarioId)}/ficha/solicitudes`, entrada),
    resolver: (id: string, modo: 'aprobacion' | 'rechazo', entrada: { motivo: string; evidenciaMfa: string }) =>
      modo === 'aprobacion' ? post(`/usuarios-internos/solicitudes-de-ficha/${encodeURIComponent(id)}/aprobacion`, entrada) : post(`/usuarios-internos/solicitudes-de-ficha/${encodeURIComponent(id)}/rechazo`, entrada),
  }
}
