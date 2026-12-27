import { HttpErrorResponse } from '@angular/common/http'

/**
 * Del error del contrato (`Error.codigo`) a un mensaje que dice qué pasó y qué hacer (regla 95.2.3).
 * Nunca se muestra el texto crudo del servidor.
 */
const MENSAJES: Readonly<Record<string, string>> = {
  'AP-CU155-01': 'Ya hay una carpeta con ese nombre. Elegí otro nombre.',
  'AP-CU155-02': 'Llegaste al máximo de 30 carpetas. Borrá una que no uses para crear otra.',
  'AP-CU155-03': 'Esa carpeta ya no está disponible. Elegí otra o dejá la conversación sin carpeta.',
  'AP-CU152-01': 'La conversación está bloqueada: no se pueden enviar mensajes.',
  'AP-CU152-02': 'El mensaje no tiene un contenido válido. Revisalo y volvé a enviarlo.',
  'AP-CU152-03': 'Ese archivo no se admite. Usá una foto JPG, PNG o WebP de hasta 10 MB, o un audio de hasta 5 minutos.',
  'AP-CU152-05': 'Enviaste muchos mensajes seguidos. Esperá un momento y volvé a intentar.',
  'AP-CU152-07': 'No se pudo guardar el archivo. Volvé a intentar en unos minutos.',
  'AP-CU154-01': 'A ese mensaje ya no se le puede reaccionar.',
  'AP-CU154-02': 'La conversación está bloqueada: no se puede reaccionar.',
  'AP-CU156-01': 'El bloqueo lo puso la otra persona: solo ella lo puede levantar.',
  'AP-CU156-02': 'Esa duración de silencio no está disponible.',
  'AP-CU157-01': 'Pasó más de una hora: ya solo podés borrarlo para vos.',
  'AP-CU157-02': 'Solo quien escribió el mensaje lo puede borrar para todos.',
  'AP-CU157-03': 'El mensaje está en revisión y no se puede borrar por ahora.',
}

export const SIN_CONEXION = 'Sin conexión con el servidor. Revisá tu conexión y volvé a intentar.'
export const TIEMPO_AGOTADO = 'La respuesta tardó demasiado y no sabemos si quedó registrado. Revisá la conversación antes de repetir.'
export const ERROR_GENERAL = 'No se pudo completar la acción. Volvé a intentar en unos minutos.'
export const NO_DISPONIBLE = 'La conversación ya no está disponible para vos.'

/**
 * Qué contestó el servidor. Quien aloja el chat puede traducir los errores antes de que lleguen (el portal lo hace en su
 * interceptor): entonces no es un `HttpErrorResponse` sino un objeto con `estado` y `codigo`, y un recurso lo envuelve en
 * `cause`. Sin mirar las tres formas, todo se leía como «desconocido».
 */
export function respuestaDe(error: unknown): { estado?: number; codigo?: string; tiempoAgotado?: boolean } {
  if (error instanceof HttpErrorResponse) return { estado: error.status, codigo: texto((error.error as { codigo?: unknown } | null)?.codigo) }
  if (!error || typeof error !== 'object') return {}
  const e = error as { estado?: unknown; codigo?: unknown; sinConexion?: unknown; tiempoAgotado?: unknown; cause?: unknown }
  if (typeof e.estado === 'number' || e.sinConexion === true || e.tiempoAgotado === true) {
    return { estado: typeof e.estado === 'number' ? e.estado : e.sinConexion === true ? 0 : undefined, codigo: texto(e.codigo), tiempoAgotado: e.tiempoAgotado === true }
  }
  return e.cause ? respuestaDe(e.cause) : {}
}
const texto = (v: unknown): string | undefined => (typeof v === 'string' && v ? v : undefined)

/** Código estable del contrato, o un código propio de la vista cuando el servidor no lo manda. */
export function codigoDe(error: unknown): string {
  const { estado, codigo, tiempoAgotado } = respuestaDe(error)
  if (codigo) return codigo
  if (tiempoAgotado) return 'TIEMPO_AGOTADO'
  if (estado === undefined) return 'DESCONOCIDO'
  if (estado === 0) return 'SIN_CONEXION'
  return estado === 404 ? 'NO_ENCONTRADO' : `HTTP_${estado}`
}

export function mensajeDe(codigo: string): string {
  if (codigo === 'SIN_CONEXION') return SIN_CONEXION
  if (codigo === 'NO_ENCONTRADO') return NO_DISPONIBLE
  if (codigo === 'TIEMPO_AGOTADO') return TIEMPO_AGOTADO
  return MENSAJES[codigo] ?? ERROR_GENERAL
}

/** Un 404 de la bandeja o de las carpetas es «no sos ADMIN/ATENCIÓN de este socio» (CU-155 1a): la vista lo muestra como sin permiso. */
export function esSinPermiso(error: unknown): boolean {
  return respuestaDe(error).estado === 404
}
