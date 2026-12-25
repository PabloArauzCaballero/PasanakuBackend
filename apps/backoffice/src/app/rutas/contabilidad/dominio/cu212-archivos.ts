import { HttpClient, HttpContext, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { CLAVE_IDEMPOTENCIA } from '../../../nucleo/idempotencia.interceptor'

/** CU-212 · El archivo que respalda una factura (R-CTB-58): se sube y se descarga; no se cambia ni se borra. */
export type ArchivoDeFactura = { archivoId: string; tipoContenido: 'application/pdf' | 'image/jpeg' | 'image/png'; tamanoBytes: number; subidoEn: string }

export const TOPE_DE_ARCHIVO = 8 * 1024 * 1024
export const MAXIMO_DE_ARCHIVOS = 5
export const FORMATO: Record<ArchivoDeFactura['tipoContenido'], string> = { 'application/pdf': 'PDF', 'image/jpeg': 'JPG', 'image/png': 'PNG' }
const EXTENSION: Record<ArchivoDeFactura['tipoContenido'], string> = { 'application/pdf': 'pdf', 'image/jpeg': 'jpg', 'image/png': 'png' }

/** «820 KB» o «3,4 MB». */
export function tamano(bytes: number): string {
  return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${String(Math.round((bytes * 10) / (1024 * 1024)) / 10).replace('.', ',')} MB`
}

/** Por qué no se sube lo elegido, antes de mandarlo. El servidor lo vuelve a mirar por su contenido (AP-CU212-02). */
export function motivoParaNoSubir(archivo: File | null): string | null {
  if (!archivo) return 'Elegí el archivo de la factura.'
  if (archivo.size === 0) return 'Ese archivo está vacío. Elegí otro.'
  return archivo.size > TOPE_DE_ARCHIVO ? 'Pesa más de 8 MB. Escanealo con menos calidad o partilo.' : null
}

/** Cómo se guarda al descargarlo: «factura-F-0001-2.pdf». */
export const nombreDeDescarga = (numeroFactura: string, orden: number, a: ArchivoDeFactura) => `factura-${numeroFactura.replace(/[^\p{L}\p{N}-]+/gu, '-')}-${orden}.${EXTENSION[a.tipoContenido]}`

export function archivosDe(facturaId: () => string) {
  const gateway = inject(GATEWAY)
  return httpResource<ArchivoDeFactura[]>(() => `${gateway}/erp/facturas-de-proveedor/${facturaId()}/archivos`, { parse: (r) => (r as { items: ArchivoDeFactura[] }).items })
}

/** La clave la da quien aloja, al elegir el archivo: el mismo archivo reintentado lleva la misma. */
export function crearSubida(): (facturaId: string, archivo: File, clave: string) => Observable<unknown> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (facturaId, archivo, clave) => {
    const cuerpo = new FormData()
    cuerpo.append('archivo', archivo)
    return http.post(`${gateway}/erp/facturas-de-proveedor/${facturaId}/archivos`, cuerpo, { context: new HttpContext().set(CLAVE_IDEMPOTENCIA, clave) })
  }
}

/** Deja rastro de quién lo descargó. */
export function crearDescargaDeArchivo(): (facturaId: string, archivoId: string) => Observable<Blob> {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (facturaId, archivoId) => http.get(`${gateway}/erp/facturas-de-proveedor/${facturaId}/archivos/${archivoId}`, { responseType: 'blob' })
}
