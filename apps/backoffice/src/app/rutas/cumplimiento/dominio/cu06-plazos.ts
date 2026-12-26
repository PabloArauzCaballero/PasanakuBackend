import { HttpClient, HttpParams } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { PaginaDePlazos, PlazoPendiente } from 'clientes/angular/cumplimiento'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'

export type { PlazoPendiente }
export type TotalesDePlazos = Pick<PaginaDePlazos, 'vencidos' | 'porVencer' | 'sinPlazo'>

/**
 * CU-06 · lo que Cumplimiento tiene vencido y lo que vence pronto (`listarPlazosDeCumplimiento`). Solo lectura. Los totales vienen con
 * cada página y son de todo, no de la página.
 */
export function plazosDeCumplimiento() {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/uif/plazos`
  const totales = signal<TotalesDePlazos | null>(null)
  const cargador = cargadorPorCursor<PlazoPendiente, { fecha: string; id: string }>(async ({ limite, cursor }) => {
    let params = new HttpParams().set('limite', limite)
    if (cursor) params = params.set('despuesDe', cursor.fecha).set('despuesDeId', cursor.id)
    const p = await firstValueFrom(http.get<PaginaDePlazos>(url, { params }))
    totales.set({ vencidos: p.vencidos, porVencer: p.porVencer, sinPlazo: p.sinPlazo })
    const siguiente = p.proximoDespuesDe && p.proximoDespuesDeId ? { fecha: p.proximoDespuesDe, id: p.proximoDespuesDeId } : null
    return { items: p.items, siguiente }
  })
  return { cargador, totales: totales.asReadonly() }
}

const UN_DIA = 86_400_000
/** El día de hoy en Bolivia, como `AAAA-MM-DD`: el plazo termina a su medianoche, esté donde esté quien mira. */
const hoyEnBolivia = (ahora: Date) => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' }).format(ahora)

export type CuantoFalta = { texto: string; tono: 'error' | 'aviso' | 'neutro' }

/** Vencido lo decide el servidor (una alerta vence a una hora, no al final del día); acá solo se cuentan los días. */
export function cuantoFalta(p: Pick<PlazoPendiente, 'situacion' | 'venceEl'>, ahora = new Date()): CuantoFalta {
  if (p.situacion === 'SIN_PLAZO' || !p.venceEl) return { texto: 'Plazo sin definir', tono: 'neutro' }
  const dias = Math.round((Date.parse(p.venceEl) - Date.parse(hoyEnBolivia(ahora))) / UN_DIA)
  if (p.situacion === 'VENCIDO') return { texto: dias >= 0 ? 'Venció hoy' : dias === -1 ? 'Venció ayer' : `Venció hace ${-dias} días`, tono: 'error' }
  return { texto: dias <= 0 ? 'Vence hoy' : dias === 1 ? 'Vence mañana' : `Vence en ${dias} días`, tono: 'aviso' }
}
