import type { EstadoDelSocket } from '../dominio/socket-de-chat'

/**
 * Qué se le dice a la persona sobre el tiempo real. La consistencia eventual se muestra, no se
 * esconde (regla 98.4.1): si no hay socket, la bandeja sigue sirviendo, pero no se actualiza sola.
 * Nunca solo con color: siempre texto.
 */
export const TEXTO_DEL_SOCKET: Readonly<Record<EstadoDelSocket, { texto: string; alerta: boolean }>> = {
  DESCONECTADO: { texto: 'Sin actualización en vivo', alerta: false },
  PIDIENDO_BOLETO: { texto: 'Conectando…', alerta: false },
  AUTENTICANDO: { texto: 'Conectando…', alerta: false },
  EN_VIVO: { texto: 'Mensajes en vivo', alerta: false },
  ESPERANDO_REINTENTO: { texto: 'Sin conexión en vivo. Reintentando…', alerta: false },
  SIN_SESION: { texto: 'Tu sesión venció. Volvé a iniciar sesión para recibir mensajes nuevos.', alerta: true },
  SIN_ACCESO: { texto: 'Ya no tenés acceso a estos chats. Revisá tu rol con el administrador del negocio.', alerta: true },
  INCOMPATIBLE: { texto: 'Hay una versión nueva del portal. Recargá la página para recibir mensajes en vivo.', alerta: true },
}
