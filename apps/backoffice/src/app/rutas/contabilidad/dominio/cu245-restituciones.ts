import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { ActoDeRestitucion } from 'clientes/angular/nucleo-financiero/model/actoDeRestitucion'
import type { EntradaActoDeRestitucion } from 'clientes/angular/nucleo-financiero/model/entradaActoDeRestitucion'
import type { ListaDeReclamosDeRestitucion } from 'clientes/angular/nucleo-financiero/model/listaDeReclamosDeRestitucion'
import type { PaginaDeRestituciones } from 'clientes/angular/nucleo-financiero/model/paginaDeRestituciones'
import type { ReclamoDeRestitucion } from 'clientes/angular/nucleo-financiero/model/reclamoDeRestitucion'
import type { Restitucion } from 'clientes/angular/nucleo-financiero/model/restitucion'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { PedirPorCursor } from '../../../nucleo/tabla/cursor'

export type { ActoDeRestitucion, EntradaActoDeRestitucion, ReclamoDeRestitucion, Restitucion }
export type TipoDePaso = 'RECUPERADA' | 'PAGO' | 'ACUERDO' | 'ASUMIDA'
export type Pago = { readonly venceEn: string; readonly monto: string }
type Cursor = { a: string; b: string }

/** El que espera a otra persona, si hay: mientras exista no se pide otro. */
export const pendienteDe = (r: Restitucion): ActoDeRestitucion | undefined => r.actos.find((a) => a.estado === 'SOLICITADO')

/** Lo que se puede registrar ahora. Un acuerdo pide las cuentas de sus pagos; asumir, las de la pérdida (lo exige el servidor). */
export function pasosPosibles(r: Restitucion): TipoDePaso[] {
  if (r.cerrada || pendienteDe(r)) return []
  return [...(r.sePuedeCobrar ? (['RECUPERADA', 'PAGO', 'ACUERDO'] as const) : []), ...(r.sePuedeAsumir ? (['ASUMIDA'] as const) : [])]
}

/** Se corrige entero, y una sola vez, un paso autorizado que no sea ya una corrección. */
export const seCorrige = (r: Restitucion, a: ActoDeRestitucion): boolean =>
  a.estado === 'AUTORIZADO' && a.tipo !== 'CORRECCION' && !pendienteDe(r) && !r.actos.some((x) => x.corrigeId === a.id && x.estado !== 'RECHAZADO')

const enCentavos = (monto: string): bigint => BigInt(monto.replace('.', ''))
/** La suma exacta de importes del contrato (`"40.00"`), sin flotantes. */
export function sumaDe(montos: readonly string[]): string {
  const total = montos.reduce((s, m) => s + enCentavos(m), 0n).toString().padStart(3, '0')
  return `${total.slice(0, -2)}.${total.slice(-2)}`
}
export const esMas = (a: string, b: string): boolean => enCentavos(a) > enCentavos(b)

/** Una fábrica en contexto de inyección: ninguna pantalla importa `HttpClient`. */
export function restitucionesDe() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/contabilidad/restituciones`
  return {
    listar: (): PedirPorCursor<Restitucion, Cursor> => async ({ limite, cursor, filtros }) => {
      const params = { ...filtros, limite: String(limite), ...(cursor ? { despuesDe: cursor.a, despuesDeId: cursor.b } : {}) }
      const p = await firstValueFrom(http.get<PaginaDeRestituciones>(base, { params }))
      return { items: p.items, siguiente: p.proximoDespuesDe && p.proximoDespuesDeId ? { a: p.proximoDespuesDe, b: p.proximoDespuesDeId } : null }
    },
    pedir: (reversoId: string, acto: EntradaActoDeRestitucion) =>
      firstValueFrom(http.post<ActoDeRestitucion>(`${base}/${reversoId}/actos`, acto, { context: contextoIdempotente() })),
    autorizar: (actoId: string) => firstValueFrom(http.post<ActoDeRestitucion>(`${base}/actos/${actoId}/autorizacion`, null)),
    rechazar: (actoId: string, motivo: string) => firstValueFrom(http.post<ActoDeRestitucion>(`${base}/actos/${actoId}/rechazo`, { motivo })),
    reclamos: async (reversoId: string) => (await firstValueFrom(http.get<ListaDeReclamosDeRestitucion>(`${base}/${reversoId}/reclamos`))).avisos,
    resolverReclamo: (avisoId: string, aceptado: boolean, motivo: string) =>
      firstValueFrom(http.post<ReclamoDeRestitucion>(`${base}/reclamos/${avisoId}/resolucion`, { aceptado, motivo })),
  }
}
export type ServicioDeRestituciones = ReturnType<typeof restitucionesDe>
