/** SHA-256 (FIPS 180-4) without waiting: `crypto.subtle` is async and only exists over HTTPS. For public texts and files, never for secrets. */
export function sha256(entrada: string | Uint8Array): Uint8Array {
  const datos = typeof entrada === 'string' ? new TextEncoder().encode(entrada) : entrada
  const bloques = new Uint8Array(Math.ceil((datos.length + 9) / 64) * 64)
  bloques.set(datos)
  bloques[datos.length] = 0x80
  const vista = new DataView(bloques.buffer)
  vista.setUint32(bloques.length - 4, datos.length * 8)
  const h = Uint32Array.from(PRIMOS.slice(0, 8), (p) => fraccion(Math.sqrt(p)))
  const w = new Uint32Array(64)
  for (let inicio = 0; inicio < bloques.length; inicio += 64) {
    for (let i = 0; i < 64; i++) w[i] = i < 16 ? vista.getUint32(inicio + i * 4) : w[i - 16]! + mezcla(w[i - 15]!, 7, 18, 3) + w[i - 7]! + mezcla(w[i - 2]!, 17, 19, 10)
    const v = h.slice()
    for (let i = 0; i < 64; i++) {
      const [a, b, c, , e, f, g] = v as unknown as [number, number, number, number, number, number, number]
      const t1 = v[7]! + (rotar(e, 6) ^ rotar(e, 11) ^ rotar(e, 25)) + ((e & f) ^ (~e & g)) + K[i]! + w[i]!
      const t2 = (rotar(a, 2) ^ rotar(a, 13) ^ rotar(a, 22)) + ((a & b) ^ (a & c) ^ (b & c))
      v.copyWithin(1, 0, 7)
      v[4] = v[4]! + t1
      v[0] = t1 + t2
    }
    for (let i = 0; i < 8; i++) h[i] = h[i]! + v[i]!
  }
  const salida = new DataView(new ArrayBuffer(32))
  h.forEach((palabra, i) => salida.setUint32(i * 4, palabra))
  return new Uint8Array(salida.buffer)
}

const rotar = (x: number, n: number) => (x >>> n) | (x << (32 - n))
const mezcla = (x: number, r1: number, r2: number, s: number) => rotar(x, r1) ^ rotar(x, r2) ^ (x >>> s)
/** First 32 bits of the fractional part: how the standard defines its constants. */
const fraccion = (x: number) => (x - Math.floor(x)) * 2 ** 32
const PRIMOS = Array.from({ length: 310 }, (_, i) => i + 2).filter((n) => !Array.from({ length: n - 2 }, (_, d) => d + 2).some((d) => n % d === 0))
const K = Uint32Array.from(PRIMOS, (p) => fraccion(Math.cbrt(p)))
