import { HttpClient } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { PaginaRetirosEnRevision } from 'clientes/angular/nucleo-financiero/model/paginaRetirosEnRevision'
import type { RetiroEnRevision } from 'clientes/angular/nucleo-financiero/model/retiroEnRevision'
import { GATEWAY } from '../../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../../nucleo/tabla/cursor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'

export type { RetiroEnRevision }

/**
 * CU-11 · bandeja de retiros que esperan la segunda firma (`listarRetirosEnRevision`, `GET /billetera/retiros`,
 * permiso `RETIRO_APROBAR`). Cursor `(despuesDeFecha, despuesDeId)` ascendente, del más antiguo al más nuevo.
 * La fila no trae nombre ni cuenta de destino (respuesta mínima del contrato). La BANDEJA no muestra los identificadores
 * de persona/billetera que sí trae (`solicitadaPor`, `cuentaBilleteraId`); el DETALLE de la decisión sí (UX-P-01, R4-16):
 * son identificadores opacos, no datos personales, y son lo único con que quien decide puede abrir el expediente.
 */
type Cursor = { a: string; b: string }

export function pedirRetirosEnRevision(http: HttpClient, gateway: string): PedirPorCursor<RetiroEnRevision, Cursor> {
  return async ({ limite, cursor }) => {
    const p = await pedirJson<PaginaRetirosEnRevision>(http, `${gateway}/billetera/retiros`, {
      limite,
      despuesDeFecha: cursor?.a,
      despuesDeId: cursor?.b,
    })
    return { items: p.items, siguiente: cursorDe(p.items, p.proximoFecha, p.proximoId) }
  }
}

/** Fábrica en contexto de inyección: la pantalla no importa `HttpClient` (checker «sin red en vista»). */
export function pedidorDeRetirosEnRevision(): PedirPorCursor<RetiroEnRevision, Cursor> {
  return pedirRetirosEnRevision(inject(HttpClient), inject(GATEWAY))
}

/** Páginas de 100 que se recorren como máximo para encontrar una orden: 1000 órdenes en revisión es un incidente, no una cola. */
export const PAGINAS_MAXIMAS_DE_BUSQUEDA = 10

/**
 * UX-P-01 · la orden que se va a decidir sale del SERVIDOR, nunca del estado de navegación. El contrato no publica
 * `GET /billetera/retiros/{id}`: se recorre la bandeja (`listarRetirosEnRevision`, el mismo permiso que aprobar) hasta
 * encontrarla, con un tope declarado. Solo se afirma «no está en revisión» si se recorrió la bandeja ENTERA; si se llegó
 * al tope con más páginas por delante, el resultado es `sinUbicar`: no se sabe, y no se dice que no exista (REV-4
 * adenda). Lo que lo resuelve de verdad es `GET /billetera/retiros/{id}` (B-20).
 */
export type ResultadoDeBusqueda = { tipo: 'hallada'; retiro: RetiroEnRevision } | { tipo: 'noEsta' } | { tipo: 'sinUbicar' }

export function crearBuscarRetiroEnRevision(paginasMaximas = PAGINAS_MAXIMAS_DE_BUSQUEDA): (ordenId: string) => Promise<ResultadoDeBusqueda> {
  const pedir = pedidorDeRetirosEnRevision()
  return async (ordenId) => {
    let cursor: Cursor | null = null
    for (let pagina = 0; pagina < paginasMaximas; pagina++) {
      const p = await pedir({ limite: 100, cursor, filtros: {} })
      const hallada = p.items.find((r) => r.ordenRetiroId === ordenId)
      if (hallada) return { tipo: 'hallada', retiro: hallada }
      if (!p.siguiente) return { tipo: 'noEsta' }
      cursor = p.siguiente
    }
    return { tipo: 'sinUbicar' }
  }
}

/** Estado de la orden que se decide: cargando, hallada, no está en revisión o error (los cuatro estados, regla 95.2). */
export class BusquedaDeRetiro {
  private readonly buscarEnRevision = crearBuscarRetiroEnRevision()
  readonly retiro = signal<RetiroEnRevision | null>(null)
  readonly estado = signal<'inactiva' | 'cargando' | 'hallada' | 'noEsta' | 'sinUbicar' | 'error'>('inactiva')

  /** `true` si la orden está en revisión y quedó cargada. No vuelve a pedir la que ya se tiene. */
  async buscar(ordenId: string): Promise<boolean> {
    if (this.retiro()?.ordenRetiroId === ordenId) return true
    this.estado.set('cargando')
    this.retiro.set(null)
    try {
      const r = await this.buscarEnRevision(ordenId)
      this.retiro.set(r.tipo === 'hallada' ? r.retiro : null)
      this.estado.set(r.tipo)
      return r.tipo === 'hallada'
    } catch {
      this.estado.set('error')
      return false
    }
  }
}
