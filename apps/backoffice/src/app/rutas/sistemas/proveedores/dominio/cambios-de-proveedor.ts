import { HttpClient } from '@angular/common/http'
import { inject, InjectionToken } from '@angular/core'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import type { EntradaCambioDeProveedor } from 'clientes/angular/notificaciones/model/entradaCambioDeProveedor'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { AccionDeProveedor } from './operacion-de-proveedor'

/**
 * Apagado hasta que `identidad` firme el acto CAMBIAR_PROVEEDOR_DE_MENSAJERIA (hoy responde AP-VAL-02): ofrecer la acción sería
 * ofrecer algo que falla. Se enciende en el PR que agrega ese acto. Es solo lo que se muestra: el permiso lo exige el servidor.
 */
export const CAMBIOS_DE_PROVEEDOR_HABILITADOS = new InjectionToken<boolean>('CAMBIOS_DE_PROVEEDOR_HABILITADOS', { factory: () => false })
export const AUN_NO_HABILITADO = 'Pedir cambios todavía no está habilitado: falta terminar la confirmación con segundo factor. Por ahora, esta pantalla es solo para mirar.'

/** E6 · Pedir, aprobar y rechazar un cambio de proveedor (CU-83). `Idempotency-Key` sale del contenido: reintentar no repite. */
export function accionesDeCambio() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/notificaciones/proveedores`
  const mandar = (ruta: string, cuerpo: object) => http.post<CambioDeProveedor>(`${base}${ruta}`, cuerpo, { context: contextoIdempotente() })
  return {
    proponer: (proveedorId: string, pedido: { accion: AccionDeProveedor; prioridad?: number; motivo: string; evidenciaMfa: string }) =>
      mandar(`/${proveedorId}/cambios`, pedido satisfies Omit<EntradaCambioDeProveedor, 'accion'> & { accion: string }),
    aprobar: (cambioId: string, evidenciaMfa: string) => mandar(`/cambios/${cambioId}/aprobacion`, { evidenciaMfa }),
    rechazar: (cambioId: string, motivo: string) => mandar(`/cambios/${cambioId}/rechazo`, { motivo }),
  }
}
