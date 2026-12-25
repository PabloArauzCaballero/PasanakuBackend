import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { firstValueFrom } from 'rxjs'
import type { ListaDeRespaldos, RespaldoRegistrado } from 'clientes/angular/auditoria'
import { GATEWAY } from '../../../nucleo/gateway'
import type { PuertoRespaldos, Respaldo } from './puertos'

/** How many backups are fetched, newest first. */
export const TOPE_DE_RESPALDOS = 200
const DIAS_PARA_VENCER = 30
const UN_DIA_MS = 24 * 60 * 60 * 1000

/** Bytes in base-1024 units with one decimal; exact integers, never a float sum (they are counts, not money). */
export function tamanoLegible(bytes: number): string {
  const unidades = ['B', 'KB', 'MB', 'GB', 'TB']
  let divisor = 1
  let i = 0
  while (bytes >= divisor * 1024 && i < unidades.length - 1) {
    divisor *= 1024
    i++
  }
  if (i === 0) return `${bytes} B`
  // Tenths by integer rounding: no float formatting of a quantity, same discipline as amounts.
  const decimas = Math.round((bytes * 10) / divisor)
  return `${Math.floor(decimas / 10)},${decimas % 10} ${unidades[i]}`
}

/** L6 · a backup never tested, or tested more than 30 days ago, is overdue. Uses the ISO instant when there is one. */
export function restauracionVencidaDe(r: Respaldo, hoy: Date = new Date()): boolean {
  const cuando = r.ultimaRestauracionProbadaIso ?? r.ultimaRestauracionProbadaEl
  if (!cuando) return true
  const probada = new Date(cuando).getTime()
  return Number.isNaN(probada) || (hoy.getTime() - probada) / UN_DIA_MS > DIAS_PARA_VENCER
}

/**
 * L6 · Sistemas › Respaldos with the REAL backups of `auditoria.respaldo_registrado` (`GET /plataforma/respaldos`).
 * The last tested restore comes derived by sha256 from the server; absent means never tested.
 */
export function filasDeRespaldos(lista: ListaDeRespaldos): Respaldo[] {
  return lista.items.map((r: RespaldoRegistrado) => ({
    id: r.id,
    origen: r.origen,
    tomadoEl: formatearFecha(r.tomadoEn),
    ultimaRestauracionProbadaEl: r.ultimaRestauracionProbadaEn ? formatearFecha(r.ultimaRestauracionProbadaEn) : null,
    ultimaRestauracionProbadaIso: r.ultimaRestauracionProbadaEn ?? null,
    archivo: r.archivo,
    tamano: tamanoLegible(r.tamanoBytes),
    sha256: r.sha256.slice(0, 12),
    resultado: r.resultado === 'EXITOSO' ? 'exitoso' : 'fallido',
  }))
}

export function puertoRespaldos(): PuertoRespaldos {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    obtener: async () => filasDeRespaldos(await firstValueFrom(http.get<ListaDeRespaldos>(`${gateway}/plataforma/respaldos?limite=${TOPE_DE_RESPALDOS}`))),
  }
}
