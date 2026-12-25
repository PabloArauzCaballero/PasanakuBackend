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
  // Las direcciones van enteras: `nucleo/tareas` las lee para saber qué cargo puede terminar cada tarea.
  const proveedores = `${inject(GATEWAY)}/notificaciones/proveedores`
  return {
    proponer: (proveedorId: string, pedido: { accion: AccionDeProveedor; prioridad?: number; motivo: string; evidenciaMfa: string }) =>
      http.post<CambioDeProveedor>(`${proveedores}/${proveedorId}/cambios`, pedido satisfies Omit<EntradaCambioDeProveedor, 'accion'> & { accion: string }, { context: contextoIdempotente() }),
    aprobar: (cambioId: string, evidenciaMfa: string) => http.post<CambioDeProveedor>(`${proveedores}/cambios/${cambioId}/aprobacion`, { evidenciaMfa }, { context: contextoIdempotente() }),
    rechazar: (cambioId: string, motivo: string) => http.post<CambioDeProveedor>(`${proveedores}/cambios/${cambioId}/rechazo`, { motivo }, { context: contextoIdempotente() }),
  }
}
