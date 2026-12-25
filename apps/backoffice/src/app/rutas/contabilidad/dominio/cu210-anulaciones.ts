import { HttpClient, HttpParams, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { contextoConClave, type Importe } from './contrato-erp'

/**
 * CU-210 · Anular una factura, un pago o una cuenta por cobrar (R-CTB-18): una persona lo pide y otra lo confirma. Quién es
 * cada una lo dice el token. Cada documento tiene su ruta porque cada uno exige el permiso de quien lo opera.
 */
export type DocumentoAnulable = 'FACTURA' | 'PAGO' | 'CUENTA_POR_COBRAR'
export type CasoDePago = 'DINERO_VOLVIO' | 'NUNCA_SALIO'
export type PedidoDeAnulacion = { motivo: string; caso?: CasoDePago; numeroDevolucion?: string }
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
  caso?: CasoDePago | null
  solicitadaEn: string
  /** La pidió esta cuenta: la puede retirar, no confirmar. */
  pedidaPorLaSesion: boolean
}

export type PagoDeFactura = { pagoId: string; monto: Importe; formaPago: string; numeroComprobante?: string | null; fechaPago: string; estado: 'VIGENTE' | 'ANULACION_PENDIENTE' | 'ANULADO'; /** Nulo mientras el libro no lo asentó. */ asientoContableId?: string | null; anulacionSinAsentar?: boolean }

const RUTAS: Record<DocumentoAnulable, string> = { FACTURA: 'facturas-de-proveedor', PAGO: 'pagos-a-proveedores', CUENTA_POR_COBRAR: 'cuentas-por-cobrar' }

/** El permiso con el que se opera cada documento: el mismo que exige el servidor para pedir y para confirmar. */
export const PERMISO_DE: Record<DocumentoAnulable, string> = {
  FACTURA: 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR',
  PAGO: 'CONTABILIDAD_ERP_PAGAR',
  CUENTA_POR_COBRAR: 'CONTABILIDAD_ERP_COBRAR',
}

/** Qué le falta al pedido, campo por campo. Vacío: se puede enviar (AP-CU210-05). */
export function faltantes(tipo: DocumentoAnulable, motivo: string, caso: string, numero: string): { motivo?: string; caso?: string; numero?: string } {
  return {
    ...(motivo.trim() ? {} : { motivo: 'Escribí por qué se anula.' }),
    ...(tipo === 'PAGO' && !caso ? { caso: 'Elegí qué pasó con el dinero.' } : {}),
    ...(tipo === 'PAGO' && caso === 'DINERO_VOLVIO' && !numero.trim() ? { numero: 'Escribí el número de la devolución.' } : {}),
  }
}

export function crearPedidoDeAnulacion(): (tipo: DocumentoAnulable, id: string, pedido: PedidoDeAnulacion) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (tipo, id, pedido) => http.post(`${gateway}/erp/${RUTAS[tipo]}/${id}/anulacion`, pedido, { context: contextoConClave() })
}

export function crearResolucion(): (a: AnulacionPendiente, resultado: Resultado) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (a, resultado) => http.post(`${gateway}/erp/${RUTAS[a.documentoTipo]}/${a.documentoId}/anulacion/resolucion`, { resultado }, { context: contextoConClave() })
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

export function pagosDeFactura(facturaId: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<{ items: PagoDeFactura[] }>(() => `${gateway}/erp/facturas-de-proveedor/${facturaId()}/pagos`)
}
