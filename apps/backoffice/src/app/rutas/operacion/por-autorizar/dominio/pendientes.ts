import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { LimiteDeReclamo } from 'clientes/angular/cumplimiento/model/limiteDeReclamo'
import type { PaginaDeReembolsosPendientes } from 'clientes/angular/aportes/model/paginaDeReembolsosPendientes'
import type { ReembolsoPendiente } from 'clientes/angular/aportes/model/reembolsoPendiente'
import type { PaginaDeReversosPendientes } from 'clientes/angular/nucleo-financiero/model/paginaDeReversosPendientes'
import type { ReversoPendiente } from 'clientes/angular/nucleo-financiero/model/reversoPendiente'
import type { DevolucionPendiente } from 'clientes/angular/tarifas/model/devolucionPendiente'
import type { PaginaDeDevolucionesPendientes } from 'clientes/angular/tarifas/model/paginaDeDevolucionesPendientes'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'
import { textosPorAutorizar as T, type Impedimento } from '../textos'

/** Las tres cosas que esperan una segunda firma. Cada una vive en su servicio: si uno no contesta, las otras se ven igual. */
export type Clase = 'reversos' | 'comisiones' | 'reembolsos'
export type Linea = { readonly cuentaCodigo: string; readonly cuentaNombre: string; readonly debe: string; readonly haber: string }
export type Pendiente = {
  readonly id: string
  readonly monto: string
  readonly moneda: string
  readonly motivo: string
  readonly detalle?: string
  readonly solicitadoPor?: string
  readonly solicitadoEn: string
  readonly sobre: { readonly nombre: string; readonly id: string }
  readonly cifras: readonly { readonly nombre: string; readonly monto: string }[]
  readonly impedimento?: Impedimento
  readonly asiento?: readonly Linea[]
  readonly dejaRestitucion?: boolean
  /** El reclamo por el que se pidió, si nació de uno. */
  readonly reclamoId?: string
  readonly reclamo?: PlazoDeReclamo
}
/** Hasta cuándo hay para contestar ese reclamo (CU-52). `sinDato`: no se pudo consultar; la firma no depende de esto. */
export type PlazoDeReclamo = { readonly sinDato: true } | (LimiteDeReclamo & { readonly sinDato?: false })
export const esMia = (p: Pendiente | null) => p?.impedimento === 'LA_PEDISTE'
export type Cursor = { a: string; b: string }
export type Pagina = { readonly items: readonly Pendiente[]; readonly siguiente: Cursor | null }

const deReverso = (r: ReversoPendiente): Pendiente => ({
  id: r.solicitudId, monto: r.monto, moneda: r.moneda, motivo: T.motivos[r.tipo] ?? r.tipo, detalle: r.motivo, solicitadoPor: r.solicitadaPor, solicitadoEn: r.solicitadaEn,
  sobre: { nombre: T.sobre.transaccion, id: r.transaccionOriginalId },
  cifras: r.yaDevuelto === '0.00' ? [] : [{ nombre: T.cifras.yaDevuelto, monto: r.yaDevuelto }, { nombre: T.cifras.queda, monto: r.queda }],
  impedimento: r.impedimento, asiento: r.contraAsiento, dejaRestitucion: r.dejaRestitucion,
})
const deComision = (r: DevolucionPendiente): Pendiente => ({
  id: r.devolucionId, monto: r.monto, moneda: r.moneda, motivo: T.motivos[r.motivo] ?? r.motivo, detalle: r.detalle, solicitadoPor: r.solicitadaPor, solicitadoEn: r.solicitadaEn,
  sobre: { nombre: T.sobre.comision, id: r.devengoId }, impedimento: r.impedimento, reclamoId: r.reclamoId,
  cifras: [{ nombre: T.cifras.cobrado, monto: r.cobrado }, { nombre: T.cifras.yaDevuelto, monto: r.yaDevuelto }, { nombre: T.cifras.sinEsta, monto: r.queda }],
})
const deReembolso = (r: ReembolsoPendiente): Pendiente => ({
  id: r.reembolsoId, monto: r.monto, moneda: r.moneda, motivo: T.motivos[r.motivo] ?? r.motivo, solicitadoPor: r.solicitadoPor, solicitadoEn: r.solicitadoEn,
  sobre: { nombre: T.sobre.pago, id: r.pagoId }, impedimento: r.impedimento,
  cifras: [{ nombre: T.cifras.pago, monto: r.montoDelPago }, { nombre: T.cifras.otros, monto: r.otrosReembolsos }, { nombre: T.cifras.conEste, monto: r.queda }],
})

/** Cada ruta devuelve su propio tipo: la clase dice cuál. */
const LEER: Record<Clase, (r: unknown) => Pendiente> = {
  reversos: (r) => deReverso(r as ReversoPendiente),
  comisiones: (r) => deComision(r as DevolucionPendiente),
  reembolsos: (r) => deReembolso(r as ReembolsoPendiente),
}
const LISTAS: Record<Clase, string> = { reversos: '/billetera/reversos/pendientes', comisiones: '/comisiones/devoluciones/pendientes', reembolsos: '/pagos/reembolsos/pendientes' }
const FIRMAS: Record<Clase, (id: string) => string> = {
  reversos: (id) => `/billetera/reversos/${id}/autorizacion`,
  comisiones: (id) => `/comisiones/devoluciones/${id}/autorizacion`,
  reembolsos: (id) => `/pagos/reembolsos/${id}/aprobacion`,
}
const RECHAZOS: Record<Clase, (id: string) => string> = {
  reversos: (id) => `/billetera/reversos/${id}/rechazo`,
  comisiones: (id) => `/comisiones/devoluciones/${id}/rechazo`,
  reembolsos: (id) => `/pagos/reembolsos/${id}/rechazo`,
}

/** La fecha límite es un dato de `cumplimiento`: si no contesta, la lista se ve igual y la tarjeta lo dice. */
async function conPlazoDelReclamo(http: HttpClient, gateway: string, items: readonly Pendiente[]): Promise<readonly Pendiente[]> {
  const reclamos = [...new Set(items.flatMap((p) => p.reclamoId ?? []))]
  if (!reclamos.length) return items
  const limites = await pedirJson<LimiteDeReclamo[]>(http, `${gateway}/reclamos/limites`, { reclamos: reclamos.join(',') }).catch(() => [])
  return items.map((p) => (p.reclamoId ? { ...p, reclamo: limites.find((l) => l.reclamoId === p.reclamoId) ?? { sinDato: true } } : p))
}

/** Fábrica en contexto de inyección. CU-14, CU-19 y CU-33: leer lo pendiente, firmarlo o rechazarlo. */
export function pendientesDe(clase: Clase) {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    async pedir(cursor: Cursor | null): Promise<Pagina> {
      type Respuesta = PaginaDeReversosPendientes | PaginaDeDevolucionesPendientes | PaginaDeReembolsosPendientes
      const p = await pedirJson<Respuesta>(http, `${gateway}${LISTAS[clase]}`, { limite: 25, despuesDe: cursor?.a, despuesDeId: cursor?.b })
      const items = p.items.map((r) => LEER[clase](r))
      return { items: await conPlazoDelReclamo(http, gateway, items), siguiente: cursorDe(items, p.proximoDespuesDe, p.proximoDespuesDeId) }
    },
    firmar: (id: string) => firstValueFrom(http.post<unknown>(`${gateway}${FIRMAS[clase](id)}`, null)),
    rechazar: (id: string, motivo: string) => firstValueFrom(http.post<unknown>(`${gateway}${RECHAZOS[clase](id)}`, { motivo })),
  }
}
