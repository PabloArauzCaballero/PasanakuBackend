import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { LimiteDeReclamo } from 'clientes/angular/cumplimiento/model/limiteDeReclamo'
import type { ProveedorPorActivar } from 'clientes/angular/aportes/model/proveedorPorActivar'
import type { ReembolsoPendiente } from 'clientes/angular/aportes/model/reembolsoPendiente'
import type { SustitucionPendiente } from 'clientes/angular/grupos/model/sustitucionPendiente'
import type { CorridaPorAprobar } from 'clientes/angular/inversiones/model/corridaPorAprobar'
import type { ReversoPendiente } from 'clientes/angular/nucleo-financiero/model/reversoPendiente'
import type { DevolucionPendiente } from 'clientes/angular/tarifas/model/devolucionPendiente'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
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
  proveedores: 'PROVEEDOR_PAGO_REGISTRAR',
  inversiones: 'INVERSIONES_PROCESAR',
  administradores: 'GRUPO_ADMINISTRADOR_SUSTITUIR',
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

type Acto = { readonly lista: string; readonly leer: (r: unknown) => Pendiente; readonly firma: (p: Pendiente) => string; readonly rechazo: (p: Pendiente) => string }
/** Cada ruta devuelve su propio tipo: la clase dice cuál. */
const ACTOS: Record<Clase, Acto> = {
  reversos: { lista: '/billetera/reversos/pendientes', leer: (r) => deReverso(r as ReversoPendiente), firma: (p) => `/billetera/reversos/${p.id}/autorizacion`, rechazo: (p) => `/billetera/reversos/${p.id}/rechazo` },
  comisiones: { lista: '/comisiones/devoluciones/pendientes', leer: (r) => deComision(r as DevolucionPendiente), firma: (p) => `/comisiones/devoluciones/${p.id}/autorizacion`, rechazo: (p) => `/comisiones/devoluciones/${p.id}/rechazo` },
  reembolsos: { lista: '/pagos/reembolsos/pendientes', leer: (r) => deReembolso(r as ReembolsoPendiente), firma: (p) => `/pagos/reembolsos/${p.id}/aprobacion`, rechazo: (p) => `/pagos/reembolsos/${p.id}/rechazo` },
  proveedores: { lista: '/pagos/proveedores/pendientes', leer: (r) => deProveedor(r as ProveedorPorActivar), firma: (p) => `/pagos/proveedores/${p.id}/activacion`, rechazo: (p) => `/pagos/proveedores/${p.id}/rechazo` },
  inversiones: { lista: '/inversiones/corridas/pendientes', leer: (r) => deCorrida(r as CorridaPorAprobar), firma: (p) => `/inversiones/corridas/${p.id}/aprobacion`, rechazo: (p) => `/inversiones/corridas/${p.id}/rechazo` },
  administradores: { lista: '/grupos/administrador/sustituciones-pendientes', leer: (r) => deSustitucion(r as SustitucionPendiente), firma: (p) => `/grupos/${p.dentroDe}/administrador/sustitucion/${p.id}/aprobacion`, rechazo: (p) => `/grupos/${p.dentroDe}/administrador/sustitucion/${p.id}/rechazo` },
}
/** La fecha límite es un dato de `cumplimiento`: si no contesta, la lista se ve igual y la tarjeta lo dice. */
async function conPlazoDelReclamo(http: HttpClient, gateway: string, items: readonly Pendiente[]): Promise<readonly Pendiente[]> {
  const reclamos = [...new Set(items.flatMap((p) => p.reclamoId ?? []))]
  if (!reclamos.length) return items
  const limites = await pedirJson<LimiteDeReclamo[]>(http, `${gateway}/reclamos/limites`, { reclamos: reclamos.join(',') }).catch(() => [])
  return items.map((p) => (p.reclamoId ? { ...p, reclamo: limites.find((l) => l.reclamoId === p.reclamoId) ?? { sinDato: true } } : p))
}

/** Fábrica en contexto de inyección: leer lo pendiente de una clase, firmarlo y rechazarlo. */
export function pendientesDe(clase: Clase) {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const acto = ACTOS[clase]
  return {
    async pedir(cursor: Cursor | null): Promise<Pagina> {
      type Respuesta = { items: unknown[]; proximoDespuesDe?: string; proximoDespuesDeId?: string }
      const p = await pedirJson<Respuesta>(http, `${gateway}${acto.lista}`, { limite: 25, despuesDe: cursor?.a, despuesDeId: cursor?.b })
      const items = p.items.map((r) => acto.leer(r))
      return { items: await conPlazoDelReclamo(http, gateway, items), siguiente: cursorDe(items, p.proximoDespuesDe, p.proximoDespuesDeId) }
    },
    firmar: (p: Pendiente) => firstValueFrom(http.post<unknown>(`${gateway}${acto.firma(p)}`, null)),
    rechazar: (p: Pendiente, motivo: string) => firstValueFrom(http.post<unknown>(`${gateway}${acto.rechazo(p)}`, { motivo })),
  }
}
