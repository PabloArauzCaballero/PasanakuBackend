import { HttpClient } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { ItemRetiro } from 'clientes/angular/nucleo-financiero/model/itemRetiro'
import type { PaginaRetiros } from 'clientes/angular/nucleo-financiero/model/paginaRetiros'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

export type { ItemRetiro }

type Cursor = { a: string; b: string }

/**
 * CU-11 · bandeja de retiros para operación (`listarRetiros`, `GET /billetera/retiros`, permiso `RETIRO_VER`). Sin estado, el
 * servidor devuelve los que siguen en curso, del más viejo al más nuevo. Qué está trabado lo decide el servidor: acá no se
 * calcula, solo se muestra.
 */
export class LecturaDeRetiros {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)
  /** Cuántos hay trabados en total según la última respuesta; `null` mientras no se sabe (cargando o con error). */
  readonly trabados = signal<number | null>(null)
  /** La hora del filtro queda fija mientras se avanza de página: si se moviera, el cursor recorrería otra lista. */
  private corte: { horas: string; hasta: string } | null = null

  readonly pedir: PedirPorCursor<ItemRetiro, Cursor> = async ({ limite, cursor, filtros }) => {
    this.trabados.set(null)
    const p = await pedirJson<PaginaRetiros>(this.http, `${this.gateway}/billetera/retiros`, {
      limite,
      estado: filtros['estado'],
      pedidoAntesDe: this.pedidoAntesDe(filtros['esperaHoras'], cursor === null),
      despuesDeFecha: cursor?.a,
      despuesDeId: cursor?.b,
    })
    this.trabados.set(p.trabados)
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoFecha, p.proximoId) }
  }

  private pedidoAntesDe(horas: string | undefined, primeraPagina: boolean): string | undefined {
    if (!horas) return undefined
    if (primeraPagina || this.corte?.horas !== horas) {
      this.corte = { horas, hasta: new Date(Date.now() - Number(horas) * 3_600_000).toISOString() }
    }
    return this.corte.hasta
  }
}
