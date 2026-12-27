import { HttpClient, HttpParams, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { contextoConClave, type Importe } from './contrato-erp'

/**
 * CU-210 · Anular una factura, un pago, una cuenta por cobrar o un cobro (R-CTB-18): una persona lo pide y otra lo confirma. Quién es
 * cada una lo dice el token. Cada documento tiene su ruta porque cada uno exige el permiso de quien lo opera.
 */
export type DocumentoAnulable = 'FACTURA' | 'PAGO' | 'CUENTA_POR_COBRAR' | 'COBRO'
export type CasoDelDinero = 'DINERO_VOLVIO' | 'NUNCA_SALIO' | 'NUNCA_ENTRO' | 'DATO_EQUIVOCADO'
export type PedidoDeAnulacion = { motivo: string; caso?: CasoDelDinero; numeroDevolucion?: string; sinOtraPersona?: true }
export type Resultado = 'CONFIRMADA' | 'DESCARTADA'

/** `AnulacionPendiente` de `erp.yaml`. */
export type AnulacionPendiente = {
  anulacionId: string
  documentoTipo: DocumentoAnulable
  documentoId: string
  numero?: string | null
  terceroRazonSocial?: string | null
  monto: Importe
  motivo: string
  caso?: CasoDelDinero | null
  solicitadaEn: string
  /** La pidió esta cuenta: la puede retirar, no confirmar. */
  pedidaPorLaSesion: boolean
  /** La pidió quien registró el pago, y dejó dicho que no había otra persona (R-CTB-57). */
  sinOtraPersona?: boolean
}

/** Un pago de una factura o un cobro de una cuenta. `asentado` falso: el libro todavía no lo registró. */
export type MovimientoDeDocumento = {
  id: string
  monto: Importe
  forma: string
  numero: string | null
  fecha: string
  estado: 'VIGENTE' | 'ANULACION_PENDIENTE' | 'ANULADO'
  asentado: boolean
  anulacionSinAsentar: boolean
  /** El pago anulado al que este corrige. */
  reemplazaA: string | null
  /** Se anuló por un dato equivocado y falta volver a cargarlo. */
  porReemplazar: boolean
  registradoPorLaSesion: boolean
}
export type TipoDeMovimiento = 'PAGO' | 'COBRO'

/** El permiso con el que se opera cada documento: el mismo que exige el servidor para pedir y para confirmar. */
export const PERMISO_DE: Record<DocumentoAnulable, string> = {
  FACTURA: 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR',
  PAGO: 'CONTABILIDAD_ERP_PAGAR',
  CUENTA_POR_COBRAR: 'CONTABILIDAD_ERP_COBRAR',
  COBRO: 'CONTABILIDAD_ERP_COBRAR',
}

/** Un pago y un cobro movieron dinero: hay que decir qué pasó con él. */
export const mueveDinero = (tipo: DocumentoAnulable) => tipo === 'PAGO' || tipo === 'COBRO'

/** Qué le falta al pedido, campo por campo. Vacío: se puede enviar (AP-CU210-05). */
export function faltantes(tipo: DocumentoAnulable, motivo: string, caso: string, numero: string): { motivo?: string; caso?: string; numero?: string } {
  return {
    ...(motivo.trim() ? {} : { motivo: 'Escribí por qué se anula.' }),
    ...(mueveDinero(tipo) && !caso ? { caso: 'Elegí qué pasó con el dinero.' } : {}),
    ...(mueveDinero(tipo) && caso === 'DINERO_VOLVIO' && !numero.trim() ? { numero: 'Escribí el número de la devolución.' } : {}),
  }
}

export function crearPedidoDeAnulacion(): (tipo: DocumentoAnulable, id: string, pedido: PedidoDeAnulacion) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  // Las rutas van enteras: `verificar_rutas_frontend.py` las compara con el contrato.
  return (tipo, id, pedido) => {
    const context = contextoConClave()
    switch (tipo) {
      case 'FACTURA': return http.post(`${gateway}/erp/facturas-de-proveedor/${id}/anulacion`, pedido, { context })
      case 'PAGO': return http.post(`${gateway}/erp/pagos-a-proveedores/${id}/anulacion`, pedido, { context })
      case 'CUENTA_POR_COBRAR': return http.post(`${gateway}/erp/cuentas-por-cobrar/${id}/anulacion`, pedido, { context })
      case 'COBRO': return http.post(`${gateway}/erp/cobros/${id}/anulacion`, pedido, { context })
    }
  }
}

export function crearResolucion(): (a: AnulacionPendiente, resultado: Resultado) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return ({ documentoTipo, documentoId }, resultado) => {
    const context = contextoConClave()
    switch (documentoTipo) {
      case 'FACTURA': return http.post(`${gateway}/erp/facturas-de-proveedor/${documentoId}/anulacion/resolucion`, { resultado }, { context })
      case 'PAGO': return http.post(`${gateway}/erp/pagos-a-proveedores/${documentoId}/anulacion/resolucion`, { resultado }, { context })
      case 'CUENTA_POR_COBRAR': return http.post(`${gateway}/erp/cuentas-por-cobrar/${documentoId}/anulacion/resolucion`, { resultado }, { context })
      case 'COBRO': return http.post(`${gateway}/erp/cobros/${documentoId}/anulacion/resolucion`, { resultado }, { context })
    }
  }
}

type Cursor = { despuesDe: string; despuesDeId: string }

/** `listarAnulacionesPendientes`: una cola, de la más vieja a la más nueva. */
export function cargadorDeAnulaciones(): CargadorDePagina<AnulacionPendiente> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/erp/anulaciones-pendientes`
  return cargadorPorCursor<AnulacionPendiente, Cursor>(async ({ limite, cursor }) => {
    let params = new HttpParams().set('limite', limite)
    if (cursor) params = params.set('despuesDe', cursor.despuesDe).set('despuesDeId', cursor.despuesDeId)
    const pagina = await firstValueFrom(http.get<{ items: AnulacionPendiente[]; hayMas: boolean }>(url, { params }))
    const ultima = pagina.items.at(-1)
    return { items: pagina.items, siguiente: pagina.hayMas && ultima ? { despuesDe: ultima.solicitadaEn, despuesDeId: ultima.anulacionId } : null }
  })
}

type DelContrato = { items: { pagoId?: string; cobroId?: string; monto: Importe; formaPago?: string; formaCobro?: string; numeroComprobante?: string | null; fechaPago?: string; fechaCobro?: string; estado: MovimientoDeDocumento['estado']; asientoContableId?: string | null; anulacionSinAsentar?: boolean; reemplazaA?: string | null; porReemplazar?: boolean; registradoPorLaSesion?: boolean }[] }

/** `listarPagosDeFactura` y `listarCobrosDeCuenta`: dicen lo mismo con otros nombres. */
export function movimientosDe(tipo: () => TipoDeMovimiento, documentoId: () => string) {
  const gateway = inject(GATEWAY)
  const url = () =>
    tipo() === 'PAGO'
      ? `${gateway}/erp/facturas-de-proveedor/${documentoId()}/pagos`
      : `${gateway}/erp/cuentas-por-cobrar/${documentoId()}/cobros`
  return httpResource<MovimientoDeDocumento[]>(url, {
    parse: (r) =>
      (r as DelContrato).items.map((m) => ({
        id: (m.pagoId ?? m.cobroId)!,
        monto: m.monto,
        forma: (m.formaPago ?? m.formaCobro)!,
        numero: m.numeroComprobante ?? null,
        fecha: (m.fechaPago ?? m.fechaCobro)!,
        estado: m.estado,
        asentado: !!m.asientoContableId,
        anulacionSinAsentar: !!m.anulacionSinAsentar,
        reemplazaA: m.reemplazaA ?? null,
        porReemplazar: !!m.porReemplazar,
        registradoPorLaSesion: !!m.registradoPorLaSesion,
      })),
  })
}
