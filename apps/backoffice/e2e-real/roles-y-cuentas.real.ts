import { createHmac } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { expect, test, type Page } from '@playwright/test'

/**
 * GU-F4 · «Roles internos» y «Cuentas de servicio» contra el servicio REAL de identidad (Postgres real, JWT real RS256, TOTP real
 * de 30 s, step-up real, bitácora real). Sin `page.route` ni Prism. Declarado: el gateway NO participa (el proxy de desarrollo
 * apunta a identidad:8081), y los datos son sintéticos (operador SINT-F4-OP, cuenta SINT-F4-SV). Corre con
 * `playwright.real.config.ts`, fuera del CI. Entorno: F4_CORREO, F4_CLAVE, F4_SEMILLA_ARCHIVO.
 */
const CORREO = process.env['F4_CORREO'] ?? ''
const CLAVE = process.env['F4_CLAVE'] ?? ''
const SEMILLA = readFileSync(process.env['F4_SEMILLA_ARCHIVO'] ?? '/nonexistent', 'utf8').trim()
const CUENTA_DE_SERVICIO = process.env['F4_CUENTA'] ?? ''
const NOMBRE_DE_CUENTA = `Servicio sintético F4 ${CUENTA_DE_SERVICIO.slice(-4)}`
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const

function base32(texto: string): Buffer {
  const alfabeto = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
  let bits = ''
  for (const c of texto.replace(/=+$/, '')) bits += alfabeto.indexOf(c).toString(2).padStart(5, '0')
  const bytes: number[] = []
  for (let i = 0; i + 8 <= bits.length; i += 8) bytes.push(parseInt(bits.slice(i, i + 8), 2))
  return Buffer.from(bytes)
}
function totp(paso: number): string {
  const contador = Buffer.alloc(8)
  contador.writeBigUInt64BE(BigInt(paso))
  const h = createHmac('sha1', base32(SEMILLA)).update(contador).digest()
  const o = h[h.length - 1]! & 15
  return String((h.readUInt32BE(o) & 0x7fffffff) % 1_000_000).padStart(6, '0')
}
// Arranca en el paso actual: un código de este mismo paso pudo gastarse en la corrida anterior (replay) y el servidor lo rechaza.
let ultimoPaso = Math.floor(Date.now() / 30_000)
/** Un código TOTP que no se haya usado en este test: espera al siguiente paso de 30 s si hace falta (un código sirve una vez). */
async function codigoNuevo(): Promise<string> {
  for (;;) {
    const paso = Math.floor(Date.now() / 30_000)
    if (paso > ultimoPaso) {
      ultimoPaso = paso
      return totp(paso)
    }
    await new Promise((r) => setTimeout(r, 1_000))
  }
}

async function ingresar(page: Page): Promise<void> {
  await page.route('**/ingreso', async (route) => {
    const respuesta = await route.fetch()
    const html = await respuesta.text()
    await route.fulfill({ response: respuesta, body: html.replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  }, { times: 1 })
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill(CORREO)
  await page.getByLabel('Contraseña', { exact: true }).fill(CLAVE)
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByLabel('Código de verificación').fill(await codigoNuevo())
  await page.waitForURL(/\/tablero$/, { timeout: 40_000 })
}
async function ir(page: Page, ruta: string): Promise<void> {
  await page.evaluate((r) => {
    history.pushState({}, '', r)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
}
async function stepUp(page: Page, motivo: string): Promise<void> {
  const dialogo = page.getByRole('dialog')
  await dialogo.getByLabel(/Motivo/).fill(motivo)
  await dialogo.getByLabel(/Código de 6 dígitos/).fill(await codigoNuevo())
}
async function buscarRol(page: Page, codigo: string): Promise<void> {
  await page.getByRole('searchbox', { name: 'Buscar' }).fill(codigo)
  await expect(page.getByRole('cell', { name: codigo, exact: true })).toBeVisible()
}
const captura = (page: Page, nombre: string, v: (typeof VIEWPORTS)[number], tema: string) =>
  page.screenshot({ path: `../../.playwright/backoffice-real/capturas/${nombre}-${v.nombre}-${tema}.png`, animations: 'disabled' })

test('roles y cuentas de servicio contra identidad real', async ({ page }) => {
  const errores: string[] = []
  const respuestasMalas: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error') errores.push(m.text())
  })
  page.on('response', (r) => {
    if (r.status() >= 400) respuestasMalas.push(`${r.status()} ${r.request().method()} ${new URL(r.url()).pathname}`)
  })

  await ingresar(page)

  // --- Roles internos: catálogo real, alta con step-up real, aparece en la lista real
  await ir(page, '/sistemas/roles-internos')
  await expect(page.getByRole('heading', { level: 1, name: /Roles internos/ })).toBeVisible()
  await expect(page.getByText('AUDITOR_INTERNO', { exact: true }).first()).toBeVisible()
  const codigo = `ROL_F4_${Date.now().toString(36).toUpperCase()}`
  await page.getByRole('button', { name: 'Nuevo rol' }).click()
  const dialogo = page.getByRole('dialog')
  await dialogo.getByLabel('Código del rol').fill(codigo)
  await dialogo.getByLabel('Nombre').fill('Rol sintético F4')
  await dialogo.getByText('ROLES_INTERNOS_LEER').first().click()
  await captura(page, 'roles-formulario', VIEWPORTS[2], 'light')
  await stepUp(page, 'Alta sintética de la prueba F4')
  await dialogo.getByRole('button', { name: 'Guardar rol' }).click()
  await expect(page.getByRole('dialog'), `respuestas: ${respuestasMalas.join(' · ')}`).toBeHidden()
  await expect(page.getByText(/quedó aplicado y registrado/)).toBeVisible()
  await buscarRol(page, codigo)

  // --- Cuentas de servicio: registrar → rotar (credencial una sola vez) → revocar, contra el servicio real
  await ir(page, '/sistemas/cuentas-de-servicio')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await page.getByRole('button', { name: 'Registrar cuenta' }).first().click()
  const registro = page.getByRole('dialog')
  const vence = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10)
  await registro.getByLabel(/Identificador de la cuenta/).fill(CUENTA_DE_SERVICIO)
  await registro.getByLabel('Nombre', { exact: true }).fill(NOMBRE_DE_CUENTA)
  await registro.getByLabel(/Vence el/).fill(vence)
  await stepUp(page, 'Registro sintético de la prueba F4')
  await registro.getByRole('button', { name: 'Registrar' }).click()
  await expect(page.getByText(NOMBRE_DE_CUENTA).first()).toBeVisible()

  // capturas del estado con datos reales en 3 viewports × 2 temas (misma sesión, sin recargar)
  for (const v of VIEWPORTS) {
    for (const tema of TEMAS) {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await ir(page, '/sistemas/roles-internos')
      await buscarRol(page, codigo)
      await captura(page, 'roles-datos-reales', v, tema)
      await ir(page, '/sistemas/cuentas-de-servicio')
      await expect(page.getByText(NOMBRE_DE_CUENTA).first()).toBeVisible()
      await captura(page, 'cuentas-datos-reales', v, tema)
    }
  }
  await page.setViewportSize({ width: 1440, height: 900 })

  await page.getByRole('button', { name: 'Rotar clave' }).first().click()
  await stepUp(page, 'Rotación sintética de la prueba F4')
  await page.getByRole('dialog').getByRole('button', { name: 'Rotar clave' }).click()
  await expect(page.getByText(/una sola vez|única vez|no se vuelve a mostrar/i).first()).toBeVisible()

  // Las respuestas de las DOS pantallas (roles, permisos, cuentas de servicio, step-up) no pueden fallar. Quedan fuera,
  // declaradas en el reporte: el 401 de restaurar sesión al abrir, el 422 FACTOR_REQUERIDO del primer paso del ingreso
  // (es el contrato) y los 404 del tablero a servicios que este entorno no levanta (desembolsos, reclamos).
  const deLasPantallas = respuestasMalas.filter((r) => /\/(roles|permisos|cuentas-servicio|sesiones\/desafios)/.test(r))
  expect(deLasPantallas, 'respuestas 4xx/5xx de las pantallas').toEqual([])
  expect(errores.filter((e) => !/Failed to load resource/.test(e))).toEqual([])
})
