import { sha256 } from '../../../../nucleo/sha256'
import type { AccionDeProveedor } from './operacion-de-proveedor'

/**
 * Lo que firma quien pide un cambio: una huella del pedido entero (proveedor, acción y prioridad), para que esa firma no sirva
 * para otro. `notificaciones` la vuelve a calcular y la compara (`GobiernoDeProveedor.recursoDelPedido`): tienen que coincidir.
 */
export function recursoDelPedido(proveedorId: string, accion: AccionDeProveedor, prioridad?: number): string {
  const b = sha256(`cambio-de-proveedor-v1|${proveedorId.toLowerCase()}|${accion}|${prioridad ?? ''}`).slice(0, 16)
  b[6] = (b[6]! & 0x0f) | 0x80
  b[8] = (b[8]! & 0x3f) | 0x80
  return Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('').replace(/^(.{8})(.{4})(.{4})(.{4})/, '$1-$2-$3-$4-')
}
