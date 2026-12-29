import type { AdjuntoDeTicket } from 'clientes/angular/conversaciones/model/adjuntoDeTicket'
import type { CategoriaDeTicket } from 'clientes/angular/conversaciones/model/categoriaDeTicket'
import type { EncuestaDeTicket } from 'clientes/angular/conversaciones/model/encuestaDeTicket'
import type { EstadoDeTicket } from 'clientes/angular/conversaciones/model/estadoDeTicket'
import type { EventoDeTicket } from 'clientes/angular/conversaciones/model/eventoDeTicket'
import type { MensajeDeTicket } from 'clientes/angular/conversaciones/model/mensajeDeTicket'
import type { NotaDeTicket } from 'clientes/angular/conversaciones/model/notaDeTicket'
import type { OperadorDeSoporte } from 'clientes/angular/conversaciones/model/operadorDeSoporte'
import type { PropuestaDeResolucion } from 'clientes/angular/conversaciones/model/propuestaDeResolucion'
import type { PrioridadDeTicket } from 'clientes/angular/conversaciones/model/prioridadDeTicket'
import type { ReclamoDeEntrega } from 'clientes/angular/conversaciones/model/reclamoDeEntrega'
import type { TicketEnAtencion } from 'clientes/angular/conversaciones/model/ticketEnAtencion'
import { mensajeDe, type ErrorTraducido } from '../../../nucleo/errores'

/** Los tipos del contrato `conversaciones` 0.2.0 (CU-161), con el nombre que usa esta sección. */
export type Ticket = TicketEnAtencion
export type Mensaje = MensajeDeTicket
export type Nota = NotaDeTicket
export type Evento = EventoDeTicket
export type Operador = OperadorDeSoporte
export type Adjunto = AdjuntoDeTicket
export type Reclamo = ReclamoDeEntrega
export type Propuesta = PropuestaDeResolucion
export type Encuesta = EncuestaDeTicket
export type Resolucion = 'NEGOCIO' | 'CLIENTE'
export type Estado = `${EstadoDeTicket}`
export type Prioridad = `${PrioridadDeTicket}`
export type Categoria = `${CategoriaDeTicket}`
export type Asignacion = 'TODOS' | 'MIOS' | 'SIN_ASIGNAR'

export const TEXTO_MAXIMO = 4000
export const NOTA_MAXIMA = 2000
export const MOTIVO_MAXIMO = 300
export const MOTIVO_MINIMO = 3
export const ALIAS_MAXIMO = 40
export const DECISION_MINIMA = 10
export const DECISION_MAXIMA = 1000

/** Los códigos de CU-160, CU-161 y CU-162 que puede ver un operador. Nunca el cuerpo crudo del backend. */
const ERRORES: Readonly<Record<string, string>> = {
  'AP-CU160-02': 'Falta escribir el mensaje.',
  'AP-CU160-03': 'El ticket ya está cerrado: no se puede escribir en él.',
  'AP-CU160-04': 'Enviaste muchos mensajes seguidos. Esperá un momento y volvé a intentar.',
  'AP-CU160-07': 'No pudimos abrir el archivo en este momento. Volvé a intentar.',
  'AP-CU161-01': 'Otro operador tomó este ticket recién. Actualizamos la ficha.',
  'AP-CU161-02': 'Este ticket ya no está a tu nombre. Actualizamos la ficha.',
  'AP-CU161-03': 'El ticket cambió de estado y ya no admite esa acción. Actualizamos la ficha.',
  'AP-CU161-04': 'Esa persona no está disponible para este ticket. Elegí a otra.',
  'AP-CU161-05': 'Ya hay una respuesta guardada con ese título. Usá otro.',
  'AP-CU161-06': 'Otra persona cambió o archivó esta respuesta mientras la editabas. Copiá lo tuyo, cerrá y volvé a abrirla.',
  'AP-CU161-07': 'Ya no entran más respuestas guardadas. Archivá las que no se usen.',
  'AP-CU162-01': 'El cliente todavía está a tiempo de contestar. Esperá su respuesta o que se cumpla su plazo.',
  'AP-CU162-02': 'Este reclamo ya terminó. Actualizamos la ficha.',
  'AP-CU162-03': 'Sos parte de ese negocio: este reclamo lo tiene que resolver otra persona. Reasignalo.',
  'AP-CU162-04': 'Primero hay que decidir el reclamo de entrega. Actualizamos la ficha.',
  'AP-CU162-05': 'Ya hay una propuesta esperando confirmación. Actualizamos la ficha.',
  'AP-CU162-06': 'Esa propuesta ya no está pendiente. Actualizamos la ficha.',
  'AP-CU162-07': 'La propusiste vos: la tiene que confirmar otra persona.',
}

/** Tras estos códigos lo que se ve quedó viejo: hay que volver a leer la ficha. */
export const FICHA_VIEJA: ReadonlySet<string> = new Set(['AP-CU160-03', 'AP-CU161-01', 'AP-CU161-02', 'AP-CU161-03', 'AP-CU162-02', 'AP-CU162-04', 'AP-CU162-05', 'AP-CU162-06'])

export function traducir(e: unknown): ErrorTraducido {
  if (e && typeof e === 'object' && typeof (e as ErrorTraducido).mensaje === 'string') {
    const t = e as ErrorTraducido
    const propio = t.codigo ? ERRORES[t.codigo] : undefined
    return propio ? { ...t, mensaje: propio } : t
  }
  return { mensaje: mensajeDe(undefined, 500) }
}
