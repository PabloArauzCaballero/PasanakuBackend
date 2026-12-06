import { mensajeDe, type ErrorTraducido } from '../../../../nucleo/errores'
import { textosSocios } from '../textos'

/**
 * Los rechazos del alta del socio, en palabras de la pantalla y ATADOS AL CAMPO que los causó (regla 95.3.2).
 *
 * `erroresInterceptor` (núcleo, fuera de este lote) entrega `{ mensaje, codigo, estado, trazaId }` y NO conserva el
 * `campo` ni el `detalle` del cuerpo (brecha L3-A8 del plan): el campo se deduce del código estable del contrato, que
 * es lo único que la UI puede distinguir. Lo que no tiene campo va arriba del formulario. Nunca el cuerpo crudo.
 */
export type Campo =
  | 'archivo'
  | 'motivo'
  | 'numeroCuenta'
  | 'titularNombre'
  | 'titularDocumento'
  | 'entidadFinanciera'
  | 'correo'
  | 'planilla'

export type Rechazo = ErrorTraducido & { campo?: Campo }

const DE_CAMPO: Readonly<Record<string, Campo>> = {
  'AP-CU143-03': 'archivo',
  'AP-CU144-01': 'planilla',
  'AP-CU149-05': 'titularNombre',
  'AP-CU11-04': 'numeroCuenta',
  'AP-CU145-01': 'correo',
  'AP-CU145-07': 'correo',
}

/** Un 413 es siempre del archivo que se subió; un 422 sin código conocido, del formulario entero. */
export function traducirRechazo(e: unknown, campoDe413: Campo = 'archivo'): Rechazo {
  if (!e || typeof e !== 'object' || typeof (e as ErrorTraducido).mensaje !== 'string') return { mensaje: mensajeDe(undefined, 500) }
  const t = e as ErrorTraducido
  const propio = t.codigo ? textosSocios.errores[t.codigo] : undefined
  const porEstado = t.estado === 413 || t.estado === 503 ? textosSocios.errores[String(t.estado)] : undefined
  const mensaje = propio ?? porEstado ?? t.mensaje
  const campo = t.estado === 413 ? campoDe413 : t.codigo ? DE_CAMPO[t.codigo] : undefined
  return { ...t, mensaje, ...(campo ? { campo } : {}) }
}

/** El mensaje si el rechazo es de `campo`; si no, nada (el error general lo muestra arriba). */
export function errorDe(rechazo: Rechazo | null, campo: Campo): string | undefined {
  return rechazo?.campo === campo ? rechazo.mensaje : undefined
}

/** Lo que va arriba del formulario: el rechazo que no tiene campo propio. */
export function errorGeneral(rechazo: Rechazo | null): Rechazo | null {
  return rechazo && !rechazo.campo ? rechazo : null
}
