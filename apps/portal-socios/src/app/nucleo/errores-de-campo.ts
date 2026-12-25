import { sinConfirmar, type ErrorTraducido } from './errores'

/**
 * Un error del servidor que vuelve a un formulario: a qué campo pertenece (regla 95.3.2) y qué se le dice a la persona.
 * `porCodigo` lo declara cada formulario según su contrato; un `detalle.campo` del servidor (AP-CU146-01) gana.
 * Lo escrito no se toca: el formulario solo pinta el error junto al campo.
 * Un rechazo de validación del esquema (400 `AP-VAL-0x`) NO trae `detalle.campo`: ningún servicio lo pone (el
 * manejador común responde sin detalle). Si el formulario cambió UN solo campo, el rechazo es de ese campo
 * (`unicoCambiado`); con más de uno no se adivina cuál y queda el error general.
 */
export type ErrorDeFormulario<C extends string> = { mensaje: string; campo?: C; sinConfirmar: boolean; trazaId?: string }

export function errorDeFormulario<C extends string>(e: ErrorTraducido, porCodigo: Partial<Record<string, C>>, campos: readonly C[] = [], unicoCambiado?: C): ErrorDeFormulario<C> {
  const delDetalle = typeof e.detalle?.['campo'] === 'string' ? (e.detalle['campo'] as C) : undefined
  const deEsquema = e.estado === 400 && (e.codigo?.startsWith('AP-VAL-') ?? false)
  const campo = delDetalle && campos.includes(delDetalle) ? delDetalle : e.codigo ? porCodigo[e.codigo] ?? (deEsquema ? unicoCambiado : undefined) : undefined
  const mensaje = sinConfirmar(e) ? `${e.mensaje} Lo que escribiste sigue acá.` : e.mensaje
  return { mensaje, campo, sinConfirmar: sinConfirmar(e), trazaId: e.trazaId }
}
