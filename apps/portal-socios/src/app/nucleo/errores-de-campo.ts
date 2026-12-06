import { sinConfirmar, type ErrorTraducido } from './errores'

/**
 * Un error del servidor que vuelve a un formulario: a qué campo pertenece (regla 95.3.2) y qué se le dice a la persona.
 * `porCodigo` lo declara cada formulario según su contrato; un `detalle.campo` del servidor (AP-CU146-01) gana.
 * Lo escrito no se toca: el formulario solo pinta el error junto al campo.
 */
export type ErrorDeFormulario<C extends string> = { mensaje: string; campo?: C; sinConfirmar: boolean; trazaId?: string }

export function errorDeFormulario<C extends string>(e: ErrorTraducido, porCodigo: Partial<Record<string, C>>, campos: readonly C[] = []): ErrorDeFormulario<C> {
  const delDetalle = typeof e.detalle?.['campo'] === 'string' ? (e.detalle['campo'] as C) : undefined
  const campo = delDetalle && campos.includes(delDetalle) ? delDetalle : e.codigo ? porCodigo[e.codigo] : undefined
  const mensaje = sinConfirmar(e) ? `${e.mensaje} Lo que escribiste sigue acá.` : e.mensaje
  return { mensaje, campo, sinConfirmar: sinConfirmar(e), trazaId: e.trazaId }
}
