import { HttpClient, HttpContext } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { CLAVE_IDEMPOTENCIA, contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { ImportacionDeCatalogo } from './tipos'

/**
 * CU-144 · La importación del catálogo de un socio desde el backoffice, contra `publicidad.yaml` 1.4.0:
 * `cargarImportacionDeCatalogo` (multipart: `planilla` CSV/XLSX ≤ 500 filas y un ZIP opcional de `imagenes`),
 * `verImportacionDeCatalogo` (las filas siguientes por `cursor`), `confirmarImportacionDeCatalogo` (solo sin errores:
 * 409 AP-CU144-02) y `descartarImportacionDeCatalogo`. Nada se publica hasta confirmar.
 */
export function accionesDeImportacion() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/socios`
  return {
    /** La clave la genera la vista al elegir la planilla (el multipart no sirve de huella para la clave por contenido). */
    cargar(socioId: string, planilla: File, imagenes: File | null, clave: string): Promise<ImportacionDeCatalogo> {
      const cuerpo = new FormData()
      cuerpo.append('planilla', planilla)
      if (imagenes) cuerpo.append('imagenes', imagenes)
      return firstValueFrom(
        http.post<ImportacionDeCatalogo>(`${base}/${socioId}/importaciones`, cuerpo, { context: new HttpContext().set(CLAVE_IDEMPOTENCIA, clave) }),
      )
    },
    ver(socioId: string, importacionId: string, cursor: string | null): Promise<ImportacionDeCatalogo> {
      const params: Record<string, string> = cursor ? { cursor } : {}
      return firstValueFrom(http.get<ImportacionDeCatalogo>(`${base}/${socioId}/importaciones/${importacionId}`, { params }))
    },
    confirmar(socioId: string, importacionId: string): Promise<ImportacionDeCatalogo> {
      return firstValueFrom(
        http.post<ImportacionDeCatalogo>(`${base}/${socioId}/importaciones/${importacionId}/confirmacion`, {}, { context: contextoIdempotente() }),
      )
    },
    descartar(socioId: string, importacionId: string): Promise<ImportacionDeCatalogo> {
      return firstValueFrom(
        http.post<ImportacionDeCatalogo>(`${base}/${socioId}/importaciones/${importacionId}/descarte`, {}, { context: contextoIdempotente() }),
      )
    },
  }
}
