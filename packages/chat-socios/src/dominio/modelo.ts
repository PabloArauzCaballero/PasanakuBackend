/**
 * Tipos del contrato `conversaciones.yaml` 0.1.0. Salen del cliente GENERADO
 * (`./gradlew :servicios:conversaciones:generarClienteAngular`): acá no se redeclara ningún campo
 * del contrato, solo se reexporta y se agregan los tipos propios de la vista.
 */
import type * as Contrato from 'clientes/angular/conversaciones'

/**
 * El generador (`typescript-angular`, `stringEnums`) emite `enum` de TypeScript: un literal del
 * contrato (`'SOCIO'`) no es asignable a `Lado.Socio`. `Literal<T>` cambia cada enum por la unión de
 * sus valores (`` `${Lado}` `` = `'CLIENTE' | 'SOCIO'`) sin redeclarar ningún campo: si el contrato
 * cambia, estos tipos cambian con él.
 */
type Literal<T> = T extends string ? `${T}` : T extends readonly (infer U)[] ? Literal<U>[] : T extends object ? { [K in keyof T]: Literal<T[K]> } : T

export type Adjunto = Literal<Contrato.Adjunto>
export type BoletoDeTiempoReal = Literal<Contrato.BoletoDeTiempoReal>
export type Carpeta = Literal<Contrato.Carpeta>
export type Conversacion = Literal<Contrato.Conversacion>
export type EntradaMensaje = Literal<Contrato.EntradaMensaje>
export type EventoDeConversacion = Literal<Contrato.EventoDeConversacion>
export type Mensaje = Literal<Contrato.Mensaje>
export type ErrorDelContrato = Literal<Contrato.ModelError>
export type PaginaDeConversaciones = Literal<Contrato.PaginaDeConversaciones>
export type PaginaDeEventos = Literal<Contrato.PaginaDeEventos>
export type PaginaDeMensajes = Literal<Contrato.PaginaDeMensajes>
export type PreferenciasDeConversacion = Literal<Contrato.PreferenciasDeConversacion>
export type Reaccion = Literal<Contrato.Reaccion>
export type Silencio = Literal<Contrato.Silencio>
export type Ubicacion = Literal<Contrato.Ubicacion>

/** Filtro de la columna de carpetas: «Todas», «Sin carpeta» o una carpeta propia del socio. */
export type FiltroDeCarpeta = { readonly tipo: 'TODAS' } | { readonly tipo: 'SIN_CARPETA' } | { readonly tipo: 'CARPETA'; readonly carpetaId: string }

/** Las reacciones del contrato (`Reaccion`), en el orden en que se ofrecen, con su texto accesible. */
export const REACCIONES = [
  { valor: 'ME_GUSTA', simbolo: '👍', nombre: 'Me gusta' },
  { valor: 'ME_ENCANTA', simbolo: '❤️', nombre: 'Me encanta' },
  { valor: 'ME_DIVIERTE', simbolo: '😂', nombre: 'Me divierte' },
  { valor: 'ME_SORPRENDE', simbolo: '😮', nombre: 'Me sorprende' },
  { valor: 'ME_ENTRISTECE', simbolo: '😢', nombre: 'Me entristece' },
  { valor: 'GRACIAS', simbolo: '🙏', nombre: 'Gracias' },
] as const

/** Duraciones de silencio del contrato (`Silencio`) con su texto. */
export const SILENCIOS = [
  { valor: 'NINGUNO', texto: 'Sin silenciar' },
  { valor: 'OCHO_HORAS', texto: 'Silenciar 8 horas' },
  { valor: 'UNA_SEMANA', texto: 'Silenciar una semana' },
  { valor: 'SIEMPRE', texto: 'Silenciar siempre' },
] as const

/** Tope de carpetas activas por socio (CU-155, AP-CU155-02). */
export const MAXIMO_DE_CARPETAS = 30

/** Resultado de una mutación: la vista decide qué mostrar sin conocer HTTP. */
export type Resultado<T = void> = { readonly ok: true; readonly valor: T } | { readonly ok: false; readonly codigo: string; readonly mensaje: string }
