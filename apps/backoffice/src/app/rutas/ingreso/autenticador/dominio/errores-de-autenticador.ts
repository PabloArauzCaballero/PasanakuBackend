import type { ErrorTraducido } from '../../../../nucleo/errores'

/**
 * What a business error of `/sesion/factores/totp*` means for the person and which field it belongs to. The backend text
 * is never shown (rule 95.2.3): every contract code has its own actionable message here.
 */
export type CampoDelAutenticador = 'codigo' | 'codigoActual'
export type ErrorDelAutenticador = {
  mensaje: string
  campo?: CampoDelAutenticador
  /** The pending factor is gone (AP-CU04-08): a new QR has to be generated. */
  factorPerdido?: boolean
  /** AP-CU04-09: a TOTP is already confirmed, there is nothing left to enrol. */
  yaConfirmado?: boolean
  /** No answer (offline, timeout, 5xx): what was typed stays and retrying is safe. */
  sinConfirmar?: boolean
  trazaId?: string
}

const POR_CODIGO: Readonly<Record<string, Omit<ErrorDelAutenticador, 'trazaId'>>> = {
  'AP-CU04-08': { factorPerdido: true, mensaje: 'El código QR que generaste ya no sirve. Generá uno nuevo y volvé a escanearlo.' },
  'AP-CU04-09': { yaConfirmado: true, mensaje: 'Tu autenticador ya está activo.' },
  'AP-CU04-06': { mensaje: 'Todavía no tenés un autenticador activo. Activalo primero y después vas a poder cambiarlo.' },
  'AP-CU04-11': { mensaje: 'Tu factor se reinscribió hace poco con ayuda de soporte. Por seguridad, vas a poder cambiarlo cuando termine el plazo de espera.' },
}

const CODIGO_QUE_NO_COINCIDE: Readonly<Record<CampoDelAutenticador, string>> = {
  codigo: 'Ese código no coincide con el QR nuevo. Revisá que el teléfono tenga la hora correcta y probá con el siguiente código.',
  codigoActual: 'Ese código no coincide con tu autenticador actual o ya se usó. Esperá el siguiente y probá de nuevo.',
}

/** @param campo the code field of the call that failed: the new factor's code or the current factor's code. */
export function errorDelAutenticador(e: ErrorTraducido, campo: CampoDelAutenticador = 'codigo'): ErrorDelAutenticador {
  if (e.codigo === 'AP-CU04-04') return { campo, mensaje: CODIGO_QUE_NO_COINCIDE[campo], trazaId: e.trazaId }
  const conocido = e.codigo ? POR_CODIGO[e.codigo] : undefined
  if (conocido) return { ...conocido, trazaId: e.trazaId }
  const estado = e.estado ?? 0
  if (e.sinConexion || e.tiempoAgotado || estado === 0 || estado >= 500) {
    return { sinConfirmar: true, mensaje: 'No pudimos confirmar si se completó. Lo que escribiste sigue acá: probá de nuevo en un momento.', trazaId: e.trazaId }
  }
  if (estado === 400) return { campo, mensaje: 'El código tiene 6 dígitos: completalo para seguir.', trazaId: e.trazaId }
  if (estado === 429) return { mensaje: 'Hiciste demasiados intentos seguidos. Esperá unos minutos antes de volver a probar.', trazaId: e.trazaId }
  if (estado === 403) return { mensaje: 'No tenés permiso para hacer esto.', trazaId: e.trazaId }
  return { mensaje: 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.', trazaId: e.trazaId }
}
