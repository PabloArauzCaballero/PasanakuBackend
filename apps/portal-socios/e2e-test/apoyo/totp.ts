import { createHmac } from 'node:crypto'

/**
 * TOTP (RFC 6238) con `node:crypto`, sin dependencias: lo que hace la aplicación de autenticación a partir de la
 * semilla en base32 que mostró `arrancar_totp_test.sh`. HMAC-SHA1, 6 dígitos y paso de 30 s por omisión (el
 * `otpauth://` que genera el guion declara exactamente eso). La semilla no se imprime ni se guarda acá.
 */
const ALFABETO = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'

export function decodificarBase32(texto: string): Buffer {
  const limpio = texto.replace(/[\s=-]/g, '').toUpperCase()
  let bits = ''
  for (const c of limpio) {
    const v = ALFABETO.indexOf(c)
    if (v < 0) throw new Error('La semilla TOTP no es base32 válida.')
    bits += v.toString(2).padStart(5, '0')
  }
  const bytes: number[] = []
  for (let i = 0; i + 8 <= bits.length; i += 8) bytes.push(parseInt(bits.slice(i, i + 8), 2))
  return Buffer.from(bytes)
}

/** El código de la ventana que contiene `ahoraMs`. */
export function codigoTotp(clave: Buffer, ahoraMs: number, opciones: { digitos?: number; periodoS?: number } = {}): string {
  const { digitos = 6, periodoS = 30 } = opciones
  const contador = Math.floor(ahoraMs / 1000 / periodoS)
  const mensaje = Buffer.alloc(8)
  mensaje.writeBigUInt64BE(BigInt(contador))
  const h = createHmac('sha1', clave).update(mensaje).digest()
  const desplazamiento = h[h.length - 1]! & 0x0f
  const binario = h.readUInt32BE(desplazamiento) & 0x7fffffff
  return String(binario % 10 ** digitos).padStart(digitos, '0')
}

/** La ventana (número de paso de 30 s) de un instante: sirve para no repetir un código ya usado. */
export const ventanaDe = (ahoraMs: number, periodoS = 30): number => Math.floor(ahoraMs / 1000 / periodoS)
