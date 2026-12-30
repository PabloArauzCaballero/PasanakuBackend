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
  return { correo: v('CORREO'), clave: v('CLAVE'), semilla: (v('SEMILLA') || readFileSync(v('SEMILLA_ARCHIVO') || '/nonexistent', 'utf8')).trim(), ultimoPaso: Math.floor(Date.now() / 30_000) }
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
  // Contra el backoffice DESPLEGADO (BACKOFFICE_URL) el gateway ya viene configurado: no se toca la pagina.
  if (!process.env['BACKOFFICE_URL']) await page.route('**/ingreso', async (route) => {
    const respuesta = await route.fetch()
    const html = await respuesta.text()
    await route.fulfill({ response: respuesta, body: html.replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  }, { times: 1 })
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill(op.correo)
  await page.getByLabel('Contraseña', { exact: true }).fill(op.clave)
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByRole('textbox', { name: /Código (del autenticador|de verificación)/ }).fill(await codigoNuevo(op))
  const entrar = page.getByRole('button', { name: 'Entrar' })
  // Según la versión del ingreso, el sexto dígito envía solo o queda el botón.
  if (await entrar.isEnabled().catch(() => false)) await entrar.click().catch(() => undefined)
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

/** EJEC-4 · los tres anchos del trabajo (390 / 768 / 1440) en claro y oscuro, desde arriba de la página (sin scroll). */
export const VISTAS = [
  { nombre: '390', width: 390, height: 844 },
  { nombre: '768', width: 768, height: 1024 },
  { nombre: '1440', width: 1440, height: 900 },
] as const
export async function capturar3x2(page: Page, carpeta: string, nombre: string): Promise<void> {
  for (const v of VISTAS) {
    for (const tema of ['light', 'dark'] as const) {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${carpeta}/${nombre}-${v.nombre}-${tema}.png`, fullPage: true, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })
  await page.emulateMedia({ colorScheme: 'light' })
}
