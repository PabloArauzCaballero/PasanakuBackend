import { HttpClient } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { ItemRecarga } from 'clientes/angular/nucleo-financiero/model/itemRecarga'
import type { PaginaRecargas } from 'clientes/angular/nucleo-financiero/model/paginaRecargas'
import type { VistaDeRecargaOperada } from 'clientes/angular/nucleo-financiero/model/vistaDeRecargaOperada'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

export type { ItemRecarga, VistaDeRecargaOperada }

/**
 * CU-10 · bandeja de recargas para operación (`listarRecargas`, `GET /billetera/recargas`, permiso `RECARGA_VER`).
 * Cursor `(despuesDeFecha, despuesDeId)` descendente, de la más nueva a la más antigua. La fila trae identificadores,
 * estado e importes con su moneda; no trae nombre de la persona (respuesta mínima del contrato).
 */
type Cursor = { a: string; b: string }

export function pedirRecargas(http: HttpClient, gateway: string): PedirPorCursor<ItemRecarga, Cursor> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaRecargas>(http, `${gateway}/billetera/recargas`, {
      limite,
      despuesDeFecha: cursor?.a,
      despuesDeId: cursor?.b,
    })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoFecha, p.proximoId) }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient` (checker «sin red en vista»). */
export function pedidorDeRecargas(): PedirPorCursor<ItemRecarga, Cursor> {
  return pedirRecargas(inject(HttpClient), inject(GATEWAY))
}

/**
 * CU-10 · la ficha de una orden para operación (`verRecargaParaOperacion`, `GET /billetera/recargas/{ordenId}/operacion`,
 * permiso `RECARGA_VER`): la orden, las discrepancias que el banco dejó y el asiento del mayor, si existe. La lectura
 * queda auditada en el servidor (90.2.7). No trae nombre de la persona.
 */
export function pedirFichaDeRecarga(http: HttpClient, gateway: string): (ordenId: string) => Promise<VistaDeRecargaOperada> {
  return (ordenId) => firstValueFrom(http.get<VistaDeRecargaOperada>(`${gateway}/billetera/recargas/${encodeURIComponent(ordenId)}/operacion`))
}

/** Estados de la ficha (regla 95.2): cargando, con datos, la orden no existe (vacío que orienta), sin acceso y error. */
export type EstadoDeFicha = 'cargando' | 'hallada' | 'noEsta' | 'sinAcceso' | 'error'

export class BusquedaDeRecarga {
  private readonly pedir = pedirFichaDeRecarga(inject(HttpClient), inject(GATEWAY))
  readonly vista = signal<VistaDeRecargaOperada | null>(null)
  readonly estado = signal<EstadoDeFicha>('cargando')
  /** El código de seguimiento del último error, para que quien lo ve pueda citarlo. */
  readonly trazaId = signal<string | undefined>(undefined)

  async buscar(ordenId: string): Promise<void> {
    this.estado.set('cargando')
    this.vista.set(null)
    this.trazaId.set(undefined)
    try {
      this.vista.set(await this.pedir(ordenId))
      this.estado.set('hallada')
    } catch (e) {
      const error = e as Partial<ErrorTraducido>
      this.trazaId.set(error.trazaId)
      this.estado.set(error.estado === 404 ? 'noEsta' : error.estado === 403 ? 'sinAcceso' : 'error')
    }
  }
}
