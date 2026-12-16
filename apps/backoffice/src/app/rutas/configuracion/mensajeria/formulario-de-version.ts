import type { EntradaVersionDePlantilla } from '../dominio/cu80-cu83-mensajeria'

export type TipoDeVariable = 'string' | 'number' | 'money' | 'date' | 'datetime'
export const TIPOS_DE_VARIABLE: readonly { valor: TipoDeVariable; texto: string }[] = [
  { valor: 'string', texto: 'Texto' },
  { valor: 'number', texto: 'Número' },
  { valor: 'money', texto: 'Importe con moneda' },
  { valor: 'date', texto: 'Fecha' },
  { valor: 'datetime', texto: 'Fecha y hora' },
]

/** Lo que la persona escribe de una versión. Los nombres de variable salen del texto; ella solo elige el tipo. */
export type BorradorDeVersion = { idioma: string; asunto: string; cuerpo: string; tipos: Readonly<Record<string, TipoDeVariable>> }

/** La misma marca que lee el servidor (`PlantillaRenderizada.MARCA`): `{{nombre}}`, con espacios opcionales adentro. */
const MARCA = /\{\{\s*([^{}\s]+)\s*\}\}/g
const NOMBRE = /^[a-zA-Z0-9_.]{1,40}$/
const IDIOMA = /^[a-z]{2}(-[A-Z]{2})?$/

/** Las variables que usa el texto, sin repetir y en orden de aparición (asunto primero). */
export function marcasDe(asunto: string, cuerpo: string): string[] {
  const nombres = new Set<string>()
  for (const m of `${asunto}\n${cuerpo}`.matchAll(MARCA)) nombres.add(m[1]!)
  return [...nombres]
}

/** Los errores de formato por campo (`idioma`, `asunto`, `cuerpo`, `variables`). Un campo vacío obligatorio no es error visible: bloquea enviar. */
export function erroresDeVersion(b: BorradorDeVersion): Record<string, string> {
  const errores: Record<string, string> = {}
  const idioma = b.idioma.trim()
  if (idioma && !IDIOMA.test(idioma)) errores['idioma'] = 'Usá el código de idioma: dos letras minúsculas y, si hace falta, la región (es o es-BO).'
  if (b.asunto.length > 160) errores['asunto'] = `El asunto admite hasta 160 caracteres (tiene ${b.asunto.length}).`
  if (b.cuerpo.length > 4000) errores['cuerpo'] = `El cuerpo admite hasta 4000 caracteres (tiene ${b.cuerpo.length}).`
  const invalidas = marcasDe(b.asunto, b.cuerpo).filter((n) => !NOMBRE.test(n))
  if (invalidas.length) errores['variables'] = `Estas marcas no son nombres válidos (letras, números, _ o ., hasta 40): ${invalidas.join(', ')}.`
  return errores
}

export const versionCompleta = (b: BorradorDeVersion): boolean => b.idioma.trim() !== '' && b.cuerpo.trim() !== '' && Object.keys(erroresDeVersion(b)).length === 0

/** El cuerpo del contrato: una variable por marca, con el tipo elegido (texto por omisión). */
export function entradaDeVersion(b: BorradorDeVersion): EntradaVersionDePlantilla {
  const asunto = b.asunto.trim()
  return {
    idioma: b.idioma.trim(),
    ...(asunto ? { asunto } : {}),
    cuerpo: b.cuerpo,
    variables: marcasDe(b.asunto, b.cuerpo).map((nombre) => ({ nombre, tipo: (b.tipos[nombre] ?? 'string') as unknown as EntradaVersionDePlantilla['variables'][number]['tipo'] })),
  }
}
