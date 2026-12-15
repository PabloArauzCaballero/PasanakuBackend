import { HttpErrorResponse } from '@angular/common/http'
import type { ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'

/** Un rechazo listo para la vista: el mensaje propio y, si corresponde, el campo del formulario al que pertenece. */
export type ErrorDeFormulario = ErrorParaVista & { codigo?: string; campo?: string }

export type TextosDeError = {
  porCodigo: Readonly<Record<string, { mensaje: string; campo?: string }>>
  sinPermiso: string
  invalido: string
  generico: string
}

/**
 * Lee un rechazo de escritura y lo traduce por `codigo` (`{codigo, mensaje, trazaId}` del servidor) a un texto propio y a
 * su campo (regla 95.3.2). Nunca usa el `mensaje` del backend: con el interceptor llega `ErrorTraducido` (ya traducido
 * por estado); sin él, un `HttpErrorResponse` cuyo cuerpo se ignora salvo `codigo` y `trazaId`.
 */
export function leerErrorDeFormulario(e: unknown, textos: TextosDeError): ErrorDeFormulario {
  const crudo = e instanceof HttpErrorResponse
  const cuerpo = crudo ? ((e.error ?? {}) as { codigo?: unknown; trazaId?: unknown }) : ((e ?? {}) as Record<string, unknown>)
  const codigo = typeof cuerpo.codigo === 'string' ? cuerpo.codigo : undefined
  const trazaId = typeof cuerpo.trazaId === 'string' ? cuerpo.trazaId : undefined
  const estado = crudo ? e.status : typeof (cuerpo as { estado?: unknown }).estado === 'number' ? ((cuerpo as { estado: number }).estado) : undefined
  const base = { codigo, trazaId, estado, sinConexion: !crudo && (cuerpo as { sinConexion?: boolean }).sinConexion === true, tiempoAgotado: !crudo && (cuerpo as { tiempoAgotado?: boolean }).tiempoAgotado === true }
  const conocido = codigo ? textos.porCodigo[codigo] : undefined
  if (conocido) return { ...base, mensaje: conocido.mensaje, campo: conocido.campo }
  if (estado === 401 || estado === 403) return { ...base, mensaje: textos.sinPermiso }
  if (estado === 400 || estado === 422) return { ...base, mensaje: textos.invalido }
  // Sin respuesta, 5xx o plazo vencido: el interceptor ya dejó un texto propio (no el del backend) que dice si pudo registrarse.
  const traducido = !crudo && typeof (cuerpo as { mensaje?: unknown }).mensaje === 'string' ? (cuerpo as { mensaje: string }).mensaje : undefined
  return { ...base, mensaje: traducido ?? textos.generico }
}

/** El error de `campo`, si el rechazo del servidor le pertenece. */
export const errorDelCampo = (error: ErrorDeFormulario | null, campo: string): string | undefined => (error?.campo === campo ? error.mensaje : undefined)

/** El rechazo que NO tiene campo: va a la alerta del pie del formulario. */
export const errorGeneral = (error: ErrorDeFormulario | null): ErrorDeFormulario | null => (error && !error.campo ? error : null)
