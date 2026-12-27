import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import type { Tono } from '@aportaya/ui/tono/tono'

/** Cómo se dice un estado del contrato: texto, tono e ícono. El tono nunca va solo: siempre con texto e ícono (95.4.6). */
export type Rotulo = { texto: string; tono: Tono; icono: NombreDeIcono; ayuda?: string }

export const ESTADO_DE_VENTA: Readonly<Record<string, Rotulo>> = {
  RETENIDA: { texto: 'Pago retenido', tono: 'aviso', icono: 'reloj', ayuda: 'El cliente pagó; el dinero se libera cuando confirmás la entrega con su código.' },
  ENTREGA_CONFIRMADA: { texto: 'Entregada', tono: 'info', icono: 'entrega', ayuda: 'Ya confirmaste la entrega; el pago se está completando.' },
  PAGADA: { texto: 'Liberada', tono: 'ok', icono: 'aprobar', ayuda: 'El dinero ya está en tu billetera.' },
  CANCELADA: { texto: 'Cancelada', tono: 'apagado', icono: 'cerrar' },
  VENCIDA: { texto: 'Vencida', tono: 'error', icono: 'alerta' },
  PAGO_FALLIDO: { texto: 'Pago fallido', tono: 'error', icono: 'advertencia' },
}

/** El pago de una venta ya entregada se devolvió: se dice en lugar del estado, que sigue siendo «pagada» en el contrato. */
export const PAGO_REVERTIDO: Rotulo = { texto: 'Pago revertido', tono: 'error', icono: 'advertencia' }

export const ESTADO_DE_PRODUCTO: Readonly<Record<string, Rotulo>> = {
  BORRADOR: { texto: 'Borrador', tono: 'neutro', icono: 'editar' },
  PUBLICADA: { texto: 'Publicado', tono: 'ok', icono: 'aprobar' },
  PAUSADA: { texto: 'Pausado', tono: 'aviso', icono: 'pausa' },
  RETIRADA: { texto: 'Retirado', tono: 'apagado', icono: 'cerrar' },
}

export const MODERACION: Readonly<Record<string, Rotulo>> = {
  EN_REVISION: { texto: 'En revisión', tono: 'info', icono: 'reloj', ayuda: 'Moderación lo revisa antes de que puedas publicarlo.' },
  APROBADA: { texto: 'Aprobado', tono: 'ok', icono: 'verificado' },
  RECHAZADA: { texto: 'Rechazado', tono: 'error', icono: 'rechazar' },
}

export const ESTADO_DE_RETIRO: Readonly<Record<string, Rotulo>> = {
  PENDIENTE: { texto: 'Pendiente', tono: 'info', icono: 'reloj' },
  AUTORIZADA: { texto: 'Procesando', tono: 'aviso', icono: 'recarga' }, // para quien retira es lo mismo que EN_PROCESO
  EN_PROCESO: { texto: 'Procesando', tono: 'aviso', icono: 'recarga' },
  PAGADA: { texto: 'Pagado', tono: 'ok', icono: 'aprobar' },
  RECHAZADA: { texto: 'Rechazado', tono: 'error', icono: 'rechazar' },
  REVERSADA: { texto: 'Revertido', tono: 'error', icono: 'deshacer' },
}

export const rotuloDe = (mapa: Readonly<Record<string, Rotulo>>, estado: string | null | undefined): Rotulo =>
  (estado && mapa[estado]) || { texto: estado ?? '—', tono: 'neutro', icono: 'info' }

/** Las listas piden una página de 50 (el máximo del contrato) y lo dicen si hay más: nunca una colección sin límite. */
export const LIMITE_DE_LISTA = 50
