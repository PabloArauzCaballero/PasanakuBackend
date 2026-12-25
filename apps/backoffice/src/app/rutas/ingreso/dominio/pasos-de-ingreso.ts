import { FactorPresentadoTipoEnum, type EntradaAutenticacion } from 'clientes/angular/identidad'

/**
 * CU-04 · Qué segundo paso pidió el servidor. Sale de su código, nunca de adivinar el rol:
 * `totp` (AP-CU04-03), `correo` (AP-CU04-10, solo TEST), `triple` (AP-CU04-13, superadministrador) y `enrolar`
 * (AP-CU04-14, CU-194: todavía no tiene autenticador y lo activa después de confirmar su correo).
 */
export type ModoDeSegundoPaso = 'totp' | 'correo' | 'triple' | 'enrolar'

const POR_CODIGO: Readonly<Record<string, ModoDeSegundoPaso>> = {
  'AP-CU04-03': 'totp',
  'AP-CU04-10': 'correo',
  'AP-CU04-13': 'triple',
  'AP-CU04-14': 'enrolar',
}

export const modoSegunCodigo = (codigo: string | undefined): ModoDeSegundoPaso | undefined => (codigo ? POR_CODIGO[codigo] : undefined)

export const TEXTOS_DEL_PASO: Readonly<Record<ModoDeSegundoPaso, { ceja: string; bajada: string }>> = {
  totp: { ceja: 'Segundo factor', bajada: 'Ingresá el código de 6 dígitos de tu aplicación de autenticación.' },
  correo: { ceja: 'Segundo factor', bajada: 'Ingresá el código que te enviamos al correo.' },
  triple: { ceja: 'Verificación de superadministrador', bajada: 'Ingresá el código del correo y el de tu aplicación de autenticación.' },
  enrolar: { ceja: 'Primer ingreso', bajada: 'Tu cuenta todavía no tiene autenticador. Ingresá el código que te enviamos al correo y lo activamos ahora.' },
}

/** 24 símbolos, con o sin guiones ni espacios (CU-195). El servidor decide si vale; acá solo se evita un envío inútil. */
export const pareceCodigoDeRespaldo = (valor: string): boolean => /^[0-9A-Za-z]{24}$/.test(valor.replace(/[\s-]/g, ''))

export type CodigosEscritos = { modo: ModoDeSegundoPaso; conRespaldo: boolean; codigo: string; codigoCorreo: string }

export function erroresDelPaso(c: CodigosEscritos): { codigo?: string; correo?: string } {
  const incompleto = c.conRespaldo ? !pareceCodigoDeRespaldo(c.codigo) : c.codigo.length !== 6
  return {
    codigo: !incompleto ? undefined : c.conRespaldo ? 'Ese código está incompleto: tiene 24 letras y números.' : 'El código tiene 6 dígitos: completalo para entrar.',
    correo: c.modo === 'triple' && !/^\d{6}$/.test(c.codigoCorreo) ? 'Completá los 6 dígitos del correo.' : undefined,
  }
}

/** Dónde viaja cada código. Al enrolar, el único es el del correo: todavía no hay un segundo factor que presentar. */
export function codigosParaEnviar(c: CodigosEscritos): Pick<EntradaAutenticacion, 'codigoCorreo' | 'factor'> {
  if (c.modo === 'enrolar') return { codigoCorreo: c.codigo }
  return {
    ...(c.modo === 'triple' ? { codigoCorreo: c.codigoCorreo } : {}),
    factor: { tipo: c.conRespaldo ? FactorPresentadoTipoEnum.Respaldo : FactorPresentadoTipoEnum.Totp, valor: c.codigo.trim() },
  }
}

/** Lo que se dice al volver al primer paso, según por qué se volvió. */
export const AVISOS: Readonly<Record<string, { tono: 'ok' | 'info'; texto: string }>> = {
  activado: { tono: 'ok', texto: 'Listo. Ingresá con tu clave y el código que muestra tu aplicación.' },
  clave: { tono: 'info', texto: 'Tu sesión se cerró porque cambiaste tu clave; entrá con tu clave nueva.' },
  inactividad: { tono: 'info', texto: 'Cerramos tu sesión porque pasaron 15 minutos sin actividad. Ingresá de nuevo y volvés a la pantalla en la que estabas.' },
}
