import { HttpClient, HttpParams, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import type { CargadorDePagina } from '../../../nucleo/tabla/tipos'
import { cargadorErpPorCursor, contextoConClave } from './contrato-erp'

/**
 * CU-102 y CU-103 · Dar de alta un proveedor, crear su orden y cargar su factura. Son tres operaciones: el proveedor se
 * reusa entre órdenes, y la factura sale de una orden aprobada. Quién carga lo dice el token, nunca el formulario.
 */
export type EstadoProveedor = 'ACTIVO' | 'BLOQUEADO' | 'INACTIVO'

/** `ProveedorEnLista` de `erp.yaml`: del documento solo llegan sus tres últimos caracteres. */
export type Proveedor = { terceroId: string; razonSocial: string; documentoFinal?: string | null; estado: EstadoProveedor; sinAutor: boolean; creadoEn: string }

export type AltaDeProveedor = { razonSocial: string; numeroDocumento: string; email?: string }
/** `yaExistia`: ese documento ya era de `razonSocial`, y no se creó otro. */
export type SalidaDeAlta = { terceroComercialId: string; razonSocial?: string; yaExistia?: boolean }
export type NuevaOrden = { terceroComercialId: string; centroCostoId?: string; numero: string; descripcion: string; monto: string }
export type NuevaFactura = { terceroComercialId: string; ordenCompraId: string; centroCostoId?: string; cuentaGastoId?: string; ivaDeclarado?: string; numeroFactura: string; fechaEmision: string; fechaVencimiento: string; monto: string }

/** «Imprenta Sur · documento …123»: distingue dos nombres iguales sin mostrar el documento. */
export const nombreDeProveedor = (p: Pick<Proveedor, 'razonSocial' | 'documentoFinal'>): string => (p.documentoFinal ? `${p.razonSocial} · documento …${p.documentoFinal}` : p.razonSocial)

export function cargadorDeProveedores(): CargadorDePagina<Proveedor> {
  return cargadorErpPorCursor<Proveedor>(inject(HttpClient), `${inject(GATEWAY)}/erp/proveedores`)
}

/** Los proveedores ACTIVOS que coinciden, buscados en el servidor. Con menos de dos letras, los más nuevos. */
export function proveedoresParaElegir(texto: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<{ items: Proveedor[] }>(() => {
    const buscar = texto().trim()
    const params = new HttpParams().set('estados', 'ACTIVO').set('limite', 25)
    return { url: `${gateway}/erp/proveedores`, params: buscar.length >= 2 ? params.set('buscar', buscar) : params }
  })
}

function crearEnvio<E, S>(ruta: string, aCuerpo: (entrada: E) => object): (entrada: E) => Observable<S> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (entrada) => http.post<S>(`${gateway}${ruta}`, aCuerpo(entrada), { context: contextoConClave() })
}

export const crearAltaDeProveedor = () => crearEnvio<AltaDeProveedor, SalidaDeAlta>('/erp/terceros', (p) => ({ tipo: 'PROVEEDOR', ...p }))
export const crearNuevaOrden = () => crearEnvio<NuevaOrden, unknown>('/erp/ordenes-de-compra', (o) => ({ ...o, moneda: 'BOB' }))
export const crearNuevaFactura = () => crearEnvio<NuevaFactura, unknown>('/erp/facturas-de-proveedor', (f) => ({ ...f, moneda: 'BOB' }))

/** A qué campo pertenece cada rechazo del servidor, para mostrarlo junto a él (regla 95.3.2). El resto va arriba. */
const CAMPO_DEL_CODIGO: Readonly<Record<string, string>> = {
  'AP-CU102-01': 'proveedor',
  'AP-CU102-02': 'documento',
  'AP-CU102-09': 'documento',
  'AP-CU102-10': 'numero',
  'AP-CU102-15': 'numero',
  'AP-CU102-16': 'motivo',
  'AP-CU102-06': 'monto',
  'AP-CU102-08': 'numero',
  'AP-CU103-03': 'numero',
  'AP-CU103-04': 'monto',
  'AP-CU103-10': 'monto',
  'AP-CU103-13': 'iva',
  'AP-CU103-12': 'emision',
}

export type Errores = Readonly<Record<string, string | undefined>>

export function errorEnSuCampo(e: ErrorTraducido): { campos: Errores; general: ErrorTraducido | null } {
  const campo = e.codigo ? CAMPO_DEL_CODIGO[e.codigo] : undefined
  return campo ? { campos: { [campo]: e.mensaje }, general: null } : { campos: {}, general: e }
}

/** Los obligatorios sin escribir, con lo que hay que poner en cada uno. */
export function vacios(valores: Readonly<Record<string, string>>, textos: Readonly<Record<string, string>>): Record<string, string> {
  return Object.fromEntries(Object.entries(textos).filter(([campo]) => !valores[campo]?.trim()))
}
