import type { AdjuntoDeTicket } from 'clientes/angular/conversaciones/model/adjuntoDeTicket'
import type { CategoriaDeTicket } from 'clientes/angular/conversaciones/model/categoriaDeTicket'
import type { EstadoDeTicket } from 'clientes/angular/conversaciones/model/estadoDeTicket'
import type { EventoDeTicket } from 'clientes/angular/conversaciones/model/eventoDeTicket'
import type { MensajeDeTicket } from 'clientes/angular/conversaciones/model/mensajeDeTicket'
import type { NotaDeTicket } from 'clientes/angular/conversaciones/model/notaDeTicket'
import type { OperadorDeSoporte } from 'clientes/angular/conversaciones/model/operadorDeSoporte'
import type { PrioridadDeTicket } from 'clientes/angular/conversaciones/model/prioridadDeTicket'
import type { TicketEnAtencion } from 'clientes/angular/conversaciones/model/ticketEnAtencion'
import { mensajeDe, type ErrorTraducido } from '../../../nucleo/errores'

/** Los tipos del contrato `conversaciones` 0.2.0 (CU-161), con el nombre que usa esta sección. */
export type Ticket = TicketEnAtencion
export type Mensaje = MensajeDeTicket
export type Nota = NotaDeTicket
export type Evento = EventoDeTicket
export type Operador = OperadorDeSoporte
export type Adjunto = AdjuntoDeTicket
export type Estado = `${EstadoDeTicket}`
export type Prioridad = `${PrioridadDeTicket}`
export type Categoria = `${CategoriaDeTicket}`
export type Asignacion = 'TODOS' | 'MIOS' | 'SIN_ASIGNAR'

export const TEXTO_MAXIMO = 4000
export const NOTA_MAXIMA = 2000
export const MOTIVO_MAXIMO = 300
export const MOTIVO_MINIMO = 3
export const ALIAS_MAXIMO = 40

/** Los códigos de CU-160 y CU-161 que puede ver un operador. Nunca el cuerpo crudo del backend. */
const ERRORES: Readonly<Record<string, string>> = {
  'AP-CU160-02': 'Falta escribir el mensaje.',
  'AP-CU160-03': 'El ticket ya está cerrado: no se puede escribir en él.',
  'AP-CU160-04': 'Enviaste muchos mensajes seguidos. Esperá un momento y volvé a intentar.',
  'AP-CU160-07': 'No pudimos abrir el archivo en este momento. Volvé a intentar.',
  'AP-CU161-01': 'Otro operador tomó este ticket recién. Actualizamos la ficha.',
  'AP-CU161-02': 'Este ticket ya no está a tu nombre. Actualizamos la ficha.',
  'AP-CU161-03': 'El ticket cambió de estado y ya no admite esa acción. Actualizamos la ficha.',
  'AP-CU161-04': 'Esa persona no está disponible para este ticket. Elegí a otra.',
}

/** Tras estos códigos lo que se ve quedó viejo: hay que volver a leer la ficha. */
export const FICHA_VIEJA: ReadonlySet<string> = new Set(['AP-CU160-03', 'AP-CU161-01', 'AP-CU161-02', 'AP-CU161-03'])

export function traducir(e: unknown): ErrorTraducido {
  if (e && typeof e === 'object' && typeof (e as ErrorTraducido).mensaje === 'string') {
    const t = e as ErrorTraducido
    const propio = t.codigo ? ERRORES[t.codigo] : undefined
    return propio ? { ...t, mensaje: propio } : t
  }
  return { mensaje: mensajeDe(undefined, 500) }
}
