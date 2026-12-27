import { HttpClient, HttpParams } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { cargadorPorCursor } from '../../../nucleo/tabla/cursor'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { contextoConClave } from './contrato-erp'

/**
 * CU-102 · Lo que se cargó antes de guardar quién lo cargaba (R-CTB-15): `listarDocumentosSinAutor` y `reconfirmarAutor`.
 * Mientras esté en la lista, sus facturas no se aprueban ni se pagan. Quien reconfirma lo decide el token, no el cuerpo.
 */
export type TipoDeDocumento = 'PROVEEDOR' | 'ORDEN' | 'FACTURA' | 'PRESUPUESTO' | 'CUENTA_POR_COBRAR'

export type DocumentoSinAutor = { documentoTipo: TipoDeDocumento; documentoId: string; referencia: string | null; terceroRazonSocial: string }

type Pagina = { items: DocumentoSinAutor[]; hayMas: boolean }
type Cursor = { despuesDe: TipoDeDocumento; despuesDeId: string }

export function cargadorDeDocumentosSinAutor(): CargadorDePagina<DocumentoSinAutor> {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/erp/documentos-sin-autor`
  return cargadorPorCursor<DocumentoSinAutor, Cursor>(async ({ limite, cursor }) => {
    let params = new HttpParams().set('limite', limite)
    if (cursor) params = params.set('despuesDe', cursor.despuesDe).set('despuesDeId', cursor.despuesDeId)
    const pagina = await firstValueFrom(http.get<Pagina>(url, { params }))
    const ultimo = pagina.items.at(-1)
    return { items: pagina.items, siguiente: pagina.hayMas && ultimo ? { despuesDe: ultimo.documentoTipo, despuesDeId: ultimo.documentoId } : null }
  })
}

export function crearReconfirmacion(): (d: DocumentoSinAutor, motivo: string) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (d, motivo) => http.post(`${gateway}/erp/documentos-sin-autor/${d.documentoTipo}/${d.documentoId}/reconfirmacion`, { motivo }, { context: contextoConClave() })
}
