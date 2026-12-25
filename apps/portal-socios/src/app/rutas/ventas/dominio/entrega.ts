import type { VentaDelSocio } from 'clientes/angular/publicidad'
import type { Plano } from '../../../nucleo/plano'

export type Venta = Plano<VentaDelSocio>

const QR = /^APORTAYA:ENTREGA:1:([0-9a-f-]{36}):(\d{8})$/i

/**
 * Lo que se escribe o lee un lector de QR, llevado a lo que admite el contrato (CU-167): ocho dígitos (con o sin
 * espacios) o el texto completo del QR. Devuelve la falta dicha para la persona, o el código listo para enviar.
 */
export function leerCodigo(texto: string, compraId: string): { codigo: string } | { falta: string } {
  const limpio = texto.trim()
  const qr = QR.exec(limpio)
  if (qr) return qr[1]!.toLowerCase() === compraId.toLowerCase() ? { codigo: limpio } : { falta: 'Ese código QR es de otra compra. Buscá la venta que corresponde.' }
  const digitos = limpio.replace(/[\s-]/g, '')
  return /^\d{8}$/.test(digitos) ? { codigo: digitos } : { falta: 'Escribí los 8 dígitos que el cliente ve en su app.' }
}

/** ¿Todavía se puede entregar? Pasado el plazo el dinero vuelve al cliente (el servidor decide; esto evita el intento). */
export const vencida = (v: Pick<Venta, 'estado' | 'venceEn'>, ahora: number = Date.now()): boolean =>
  v.estado === 'RETENIDA' && !!v.venceEn && Date.parse(v.venceEn) <= ahora

export const seEntrega = (v: Venta): boolean => v.estado === 'RETENIDA' && !vencida(v)
