import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { PartidaAAclarar } from 'clientes/angular/garantia/model/partidaAAclarar'
import type { PartidaFirmada } from 'clientes/angular/garantia/model/partidaFirmada'
import type { PartidasAAclarar } from 'clientes/angular/garantia/model/partidasAAclarar'
import { GATEWAY } from '../../../../nucleo/gateway'

export type { PartidaAAclarar }
export type Acto = 'proponer' | 'autorizar'

/** CU-29 · las partidas a aclarar: una persona propone devolverla y **otra** autoriza (lo exige el servidor). */
export function partidasAAclararDe() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/garantia/partidas-a-aclarar`
  return {
    listar: () => firstValueFrom(http.get<PartidasAAclarar>(base)).then((r) => r.partidas),
    // Cada ruta escrita entera: verificar_rutas_frontend las cruza contra el contrato.
    proponer: (id: string, motivo: string) => firstValueFrom(http.post<PartidaFirmada>(`${base}/${encodeURIComponent(id)}/propuesta`, { motivo })),
    autorizar: (id: string, motivo: string) => firstValueFrom(http.post<PartidaFirmada>(`${base}/${encodeURIComponent(id)}/autorizacion`, { motivo })),
  }
}
