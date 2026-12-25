import type { ErrorDeGobierno } from '../dominio/errores-de-gobierno'

/** The registration form's own fields. The shared translator tags every CU-136 field error as `rol`; this form knows better. */
export type CampoDelRegistro = 'cuenta' | 'nombre' | 'vigencia'

const CAMPO_POR_CODIGO: Readonly<Record<string, CampoDelRegistro>> = {
  'AP-CU136-01': 'nombre',
  'AP-CU136-03': 'vigencia',
  'AP-CU136-05': 'cuenta',
  'AP-CU136-06': 'cuenta',
}

/** Which field of the registration form a rejection belongs to (rule 95.3.2), or `undefined` when it is general. */
export function campoDelRegistro(e: ErrorDeGobierno | null): CampoDelRegistro | undefined {
  return e?.codigo ? CAMPO_POR_CODIGO[e.codigo] : undefined
}

/** The message to show under `campo`, only when the rejection belongs to it. */
export function errorDelCampo(e: ErrorDeGobierno | null, campo: CampoDelRegistro): string | undefined {
  return e && campoDelRegistro(e) === campo ? e.mensaje : undefined
}
