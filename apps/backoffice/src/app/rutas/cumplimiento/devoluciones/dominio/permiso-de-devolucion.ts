import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { DevolucionPorPermitir } from 'clientes/angular/nucleo-financiero/model/devolucionPorPermitir'
import type { PermisoDeDevolucion } from 'clientes/angular/nucleo-financiero/model/permisoDeDevolucion'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'

/**
 * CU-14 · R-BIL-65 · las dos firmas del permiso de una sola devolución de un negocio frenado. Ninguna mueve plata ni libera al
 * negocio; la devolución la sigue autorizando Contabilidad.
 */
export function accionesDePermiso() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    ver: (solicitudId: string): Promise<DevolucionPorPermitir> =>
      firstValueFrom(http.get<DevolucionPorPermitir>(`${gateway}/contabilidad/reversos/${encodeURIComponent(solicitudId)}/permiso-de-devolucion`)),
    pedir: (solicitudId: string, motivo: string): Promise<PermisoDeDevolucion> =>
      firstValueFrom(http.post<PermisoDeDevolucion>(`${gateway}/contabilidad/reversos/${encodeURIComponent(solicitudId)}/permiso-de-devolucion`, { motivo }, { context: contextoIdempotente() })),
    aprobar: (solicitudId: string): Promise<PermisoDeDevolucion> =>
      firstValueFrom(http.post<PermisoDeDevolucion>(`${gateway}/contabilidad/reversos/${encodeURIComponent(solicitudId)}/permiso-de-devolucion/aprobacion`, null, { context: contextoIdempotente() })),
  }
}
