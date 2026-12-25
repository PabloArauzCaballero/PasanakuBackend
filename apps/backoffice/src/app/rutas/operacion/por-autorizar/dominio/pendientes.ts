import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { ProveedorPorActivar } from 'clientes/angular/aportes/model/proveedorPorActivar'
import type { ReembolsoPendiente } from 'clientes/angular/aportes/model/reembolsoPendiente'
import type { SustitucionPendiente } from 'clientes/angular/grupos/model/sustitucionPendiente'
import type { CorridaPorAprobar } from 'clientes/angular/inversiones/model/corridaPorAprobar'
import type { ReversoPendiente } from 'clientes/angular/nucleo-financiero/model/reversoPendiente'
import type { DevolucionPendiente } from 'clientes/angular/tarifas/model/devolucionPendiente'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import { cursorDe, pedirJson } from '../../dominio/bandeja-por-cursor'
import { deCorrida, deProveedor, deSustitucion } from './actos-de-produccion'
import { textosPorAutorizar as T, type Impedimento } from '../textos'

/** Lo que espera una segunda firma. Cada clase vive en su servicio: si uno no contesta, las otras se ven igual. */
export type Clase = 'reversos' | 'comisiones' | 'reembolsos' | 'proveedores' | 'inversiones' | 'administradores'
/** El permiso que pide el servidor para leer y firmar cada clase: sin él, su sección no aparece. */
export const PERMISO: Readonly<Record<Clase, string>> = {
  reversos: 'REVERSO_AUTORIZAR',
  comisiones: 'REVERSO_AUTORIZAR',
  reembolsos: 'REVERSO_AUTORIZAR',
  proveedores: 'PROVEEDOR_PAGO_ACTIVAR',
  inversiones: 'INVERSIONES_APROBAR',
  administradores: 'GRUPO_SUSTITUCION_APROBAR',
}
export type Linea = { readonly cuentaCodigo: string; readonly cuentaNombre: string; readonly debe: string; readonly haber: string }
export type Pendiente = {
  readonly id: string
  /** Los actos sin importe llevan título en su lugar. */
  readonly monto?: string
  readonly titulo?: string
  readonly moneda?: string
  readonly motivo: string
  readonly detalle?: string
  readonly solicitadoPor?: string
  readonly solicitadoEn: string
  /** El grupo del pedido: va en la ruta para firmarlo. */
  readonly dentroDe?: string
  readonly sobre?: { readonly nombre: string; readonly id: string }
  readonly cambio?: { readonly antes: string; readonly despues: string }
  readonly datos?: readonly { readonly nombre: string; readonly texto?: string; readonly id?: string }[]
  readonly cifras: readonly { readonly nombre: string; readonly monto: string }[]
  readonly impedimento?: Impedimento
  readonly asiento?: readonly Linea[]
  readonly dejaRestitucion?: boolean
}
export const esMia = (p: Pendiente | null) => p?.impedimento === 'LA_PEDISTE'
export type Cursor = { a: string; b: string }
export type Pagina = { readonly items: readonly Pendiente[]; readonly siguiente: Cursor | null }

const deReverso = (r: ReversoPendiente): Pendiente => ({
  id: r.solicitudId, monto: r.monto, moneda: r.moneda, motivo: T.motivos[r.tipo] ?? r.tipo, detalle: r.motivo, solicitadoPor: r.solicitadaPor, solicitadoEn: r.solicitadaEn,
  sobre: { nombre: T.sobre.transaccion, id: r.transaccionOriginalId }, cifras: [], impedimento: r.impedimento, asiento: r.contraAsiento, dejaRestitucion: r.dejaRestitucion,
})
const deComision = (r: DevolucionPendiente): Pendiente => ({
  id: r.devolucionId, monto: r.monto, moneda: r.moneda, motivo: T.motivos[r.motivo] ?? r.motivo, detalle: r.detalle, solicitadoPor: r.solicitadaPor, solicitadoEn: r.solicitadaEn,
  sobre: { nombre: T.sobre.comision, id: r.devengoId }, impedimento: r.impedimento,
  cifras: [{ nombre: T.cifras.cobrado, monto: r.cobrado }, { nombre: T.cifras.yaDevuelto, monto: r.yaDevuelto }, { nombre: T.cifras.sinEsta, monto: r.queda }],
})
const deReembolso = (r: ReembolsoPendiente): Pendiente => ({
  id: r.reembolsoId, monto: r.monto, moneda: r.moneda, motivo: T.motivos[r.motivo] ?? r.motivo, solicitadoPor: r.solicitadoPor, solicitadoEn: r.solicitadoEn,
  sobre: { nombre: T.sobre.pago, id: r.pagoId }, impedimento: r.impedimento,
  cifras: [{ nombre: T.cifras.pago, monto: r.montoDelPago }, { nombre: T.cifras.otros, monto: r.otrosReembolsos }, { nombre: T.cifras.conEste, monto: r.queda }],
})

type Acto = { readonly lista: string; readonly leer: (r: unknown) => Pendiente; readonly firma: (p: Pendiente) => string; readonly rechazo: (p: Pendiente) => string; readonly soloOtraPersona?: true }
/** Cada ruta devuelve su propio tipo: la clase dice cuál. `soloOtraPersona`: quien lo pidió tampoco lo rechaza. */
const ACTOS: Record<Clase, Acto> = {
  reversos: { lista: '/billetera/reversos/pendientes', leer: (r) => deReverso(r as ReversoPendiente), firma: (p) => `/billetera/reversos/${p.id}/autorizacion`, rechazo: (p) => `/billetera/reversos/${p.id}/rechazo` },
  comisiones: { lista: '/comisiones/devoluciones/pendientes', leer: (r) => deComision(r as DevolucionPendiente), firma: (p) => `/comisiones/devoluciones/${p.id}/autorizacion`, rechazo: (p) => `/comisiones/devoluciones/${p.id}/rechazo` },
  reembolsos: { lista: '/pagos/reembolsos/pendientes', leer: (r) => deReembolso(r as ReembolsoPendiente), firma: (p) => `/pagos/reembolsos/${p.id}/aprobacion`, rechazo: (p) => `/pagos/reembolsos/${p.id}/rechazo` },
  proveedores: { lista: '/pagos/proveedores/pendientes', leer: (r) => deProveedor(r as ProveedorPorActivar), firma: (p) => `/pagos/proveedores/${p.id}/activacion`, rechazo: (p) => `/pagos/proveedores/${p.id}/rechazo`, soloOtraPersona: true },
  inversiones: { lista: '/inversiones/corridas/pendientes', leer: (r) => deCorrida(r as CorridaPorAprobar), firma: (p) => `/inversiones/corridas/${p.id}/aprobacion`, rechazo: (p) => `/inversiones/corridas/${p.id}/rechazo`, soloOtraPersona: true },
  administradores: { lista: '/grupos/administrador/sustituciones-pendientes', leer: (r) => deSustitucion(r as SustitucionPendiente), firma: (p) => `/grupos/${p.dentroDe}/administrador/sustitucion/${p.id}/aprobacion`, rechazo: (p) => `/grupos/${p.dentroDe}/administrador/sustitucion/${p.id}/rechazo`, soloOtraPersona: true },
}
/** Retirar el pedido propio, solo donde el servidor lo acepta. */
export const seRetira = (clase: Clase): boolean => !ACTOS[clase].soloOtraPersona

/** Fábrica en contexto de inyección: leer lo pendiente de una clase, firmarlo o rechazarlo. Cada acto lleva su propia clave. */
export function pendientesDe(clase: Clase) {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const acto = ACTOS[clase]
  return {
    async pedir(cursor: Cursor | null): Promise<Pagina> {
      type Respuesta = { items: unknown[]; proximoDespuesDe?: string; proximoDespuesDeId?: string }
      const p = await pedirJson<Respuesta>(http, `${gateway}${acto.lista}`, { limite: 25, despuesDe: cursor?.a, despuesDeId: cursor?.b })
      const items = p.items.map((r) => acto.leer(r))
      return { items, siguiente: cursorDe(items, p.proximoDespuesDe, p.proximoDespuesDeId) }
    },
    firmar: (p: Pendiente) => firstValueFrom(http.post<unknown>(`${gateway}${acto.firma(p)}`, null, { context: contextoIdempotente() })),
    rechazar: (p: Pendiente, motivo: string) => firstValueFrom(http.post<unknown>(`${gateway}${acto.rechazo(p)}`, { motivo }, { context: contextoIdempotente() })),
  }
}
