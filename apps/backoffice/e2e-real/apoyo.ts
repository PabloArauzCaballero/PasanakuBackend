import { createHmac } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { expect, type Page } from '@playwright/test'

/**
 * Apoyo de las pruebas contra identidad REAL (GU-F5): un operador sintético con su TOTP real. Cada operador lleva su propio
 * «último paso usado»: un código sirve una sola vez, y esperar el siguiente paso de 30 s es parte de la prueba.
 */
export type Operador = { correo: string; clave: string; semilla: string; ultimoPaso: number }

export function operador(prefijo: string): Operador {
  const v = (n: string) => process.env[`${prefijo}_${n}`] ?? ''
  return { correo: v('CORREO'), clave: v('CLAVE'), semilla: readFileSync(v('SEMILLA_ARCHIVO') || '/nonexistent', 'utf8').trim(), ultimoPaso: Math.floor(Date.now() / 30_000) }
}

function base32(texto: string): Buffer {
  const alfabeto = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
  let bits = ''
  for (const c of texto.replace(/=+$/, '')) bits += alfabeto.indexOf(c).toString(2).padStart(5, '0')
  const bytes: number[] = []
  for (let i = 0; i + 8 <= bits.length; i += 8) bytes.push(parseInt(bits.slice(i, i + 8), 2))
  return Buffer.from(bytes)
}
function totp(semilla: string, paso: number): string {
  const contador = Buffer.alloc(8)
  contador.writeBigUInt64BE(BigInt(paso))
  const h = createHmac('sha1', base32(semilla)).update(contador).digest()
  const o = h[h.length - 1]! & 15
  return String((h.readUInt32BE(o) & 0x7fffffff) % 1_000_000).padStart(6, '0')
}
export async function codigoNuevo(op: Operador): Promise<string> {
  for (;;) {
    const paso = Math.floor(Date.now() / 30_000)
    if (paso > op.ultimoPaso) {
      op.ultimoPaso = paso
      return totp(op.semilla, paso)
    }
    await new Promise((r) => setTimeout(r, 1_000))
  }
}

export async function ingresar(page: Page, op: Operador): Promise<void> {
  await page.route('**/ingreso', async (route) => {
    const respuesta = await route.fetch()
    const html = await respuesta.text()
    await route.fulfill({ response: respuesta, body: html.replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  }, { times: 1 })
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill(op.correo)
  await page.getByLabel('Contraseña', { exact: true }).fill(op.clave)
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByLabel('Código de verificación').fill(await codigoNuevo(op))
  await page.waitForURL(/\/tablero$/, { timeout: 40_000 })
}
export async function ir(page: Page, ruta: string): Promise<void> {
  await page.evaluate((r) => {
    history.pushState({}, '', r)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
}
/** Llena motivo y código de segundo factor del diálogo abierto. */
export async function stepUp(page: Page, op: Operador, motivo: string): Promise<void> {
  const dialogo = page.getByRole('dialog')
  await dialogo.getByLabel(/Motivo/).fill(motivo)
  await dialogo.getByLabel(/Código de 6 dígitos/).fill(await codigoNuevo(op))
}
export async function buscarRol(page: Page, codigo: string): Promise<void> {
  await page.getByRole('searchbox', { name: 'Buscar' }).fill(codigo)
  await expect(page.getByRole('cell', { name: codigo, exact: true })).toBeVisible()
}
export function vigilar(page: Page): { malas: string[]; errores: string[] } {
  const estado = { malas: [] as string[], errores: [] as string[] }
  page.on('console', (m) => {
    if (m.type() === 'error') estado.errores.push(m.text())
  })
  page.on('response', (r) => {
    if (r.status() >= 400) estado.malas.push(`${r.status()} ${r.request().method()} ${new URL(r.url()).pathname}`)
  })
  return estado
}
