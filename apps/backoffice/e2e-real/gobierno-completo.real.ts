import { expect, test, type Browser } from '@playwright/test'
import { buscarRol, ingresar, ir, operador, stepUp, vigilar, type Operador } from './apoyo'

/**
 * GU-F5 (H3.M8) · lo que faltaba contra identidad REAL: editar y retirar un rol, cuatro ojos con DOS operadores de verdad
 * (el que propone no puede aprobar; el segundo aprueba con su propio TOTP) y revocar una cuenta de servicio. Sin `page.route`.
 * Declarado: sin gateway (el proxy apunta a identidad:8081) y sin Kafka. Corre con `playwright.real.config.ts`, fuera del CI.
 * Entorno: F4_* (operador A), F5_* (operador B), F5_CUENTA (usuario con rol SERVICIO_* sin registrar).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const CUENTA = process.env['F5_CUENTA'] ?? ''
const sufijo = Date.now().toString(36).toUpperCase()

async function nuevoRol(page: import('@playwright/test').Page, op: Operador, codigo: string, nombre: string, permiso: string) {
  await page.getByRole('button', { name: 'Nuevo rol' }).click()
  const d = page.getByRole('dialog')
  await d.getByLabel('Código del rol').fill(codigo)
  await d.getByLabel('Nombre').fill(nombre)
  await d.getByText(permiso, { exact: true }).first().click()
  await stepUp(page, op, `Alta sintética ${codigo}`)
  await d.getByRole('button', { name: 'Guardar rol' }).click()
  await expect(page.getByRole('dialog')).toBeHidden()
}
async function sesionDe(browser: Browser, op: Operador) {
  const page = await (await browser.newContext()).newPage()
  const vigia = vigilar(page)
  await ingresar(page, op)
  return { page, vigia }
}

test('editar, retirar, cuatro ojos con dos operadores y revocar, contra identidad real', async ({ browser }) => {
  const a = operador('F4')
  const b = operador('F5')
  const { page, vigia } = await sesionDe(browser, a)

  // --- editar y retirar un rol de riesgo bajo (sin segunda persona)
  const bajo = `ROL_F5_B${sufijo}`
  await ir(page, '/sistemas/roles-internos')
  await expect(page.getByRole('heading', { level: 1, name: /Roles internos/ })).toBeVisible()
  await nuevoRol(page, a, bajo, 'Rol bajo F5', 'ROLES_INTERNOS_LEER')
  await expect(page.getByText(/quedó aplicado y registrado/)).toBeVisible()
  await buscarRol(page, bajo)
  await page.getByRole('button', { name: /Editar rol/ }).click()
  const edicion = page.getByRole('dialog')
  await edicion.getByLabel('Nombre').fill('Rol bajo F5 editado')
  await stepUp(page, a, 'Edición sintética F5')
  await edicion.getByRole('button', { name: 'Guardar rol' }).click()
  await expect(page.getByRole('dialog')).toBeHidden()
  await buscarRol(page, bajo)
  await expect(page.getByRole('cell', { name: 'Rol bajo F5 editado', exact: true })).toBeVisible()
  await page.getByRole('button', { name: /Ver permisos/ }).click()
  await page.getByRole('button', { name: 'Retirar rol' }).click()
  await stepUp(page, a, 'Retiro sintético F5')
  await page.getByRole('dialog').getByRole('button', { name: 'Retirar rol' }).click()
  await expect(page.getByRole('dialog')).toBeHidden()
  await page.getByRole('searchbox', { name: 'Buscar' }).fill(bajo)
  await expect(page.getByRole('cell', { name: bajo, exact: true })).toBeHidden()

  // --- cuatro ojos: A propone un rol con un permiso de riesgo ALTO; queda pendiente y A no lo puede aprobar
  const alto = `ROL_F5_A${sufijo}`
  await nuevoRol(page, a, alto, 'Rol alto F5', 'CATALOGO_EDITAR')
  await expect(page.getByText(/Quedó pendiente/)).toBeVisible()
  await expect(page.getByText(alto).first()).toBeVisible()
  await page.getByRole('button', { name: 'Aprobar' }).first().click()
  await stepUp(page, a, 'Auto-aprobación sintética F5')
  await page.getByRole('dialog').getByRole('button', { name: 'Aprobar cambio' }).click()
  await expect(page.getByRole('dialog').getByText(/otra persona/i).first()).toBeVisible()
  await page.getByRole('dialog').getByRole('button', { name: 'Cancelar' }).click()
  for (const v of VIEWPORTS) {
    for (const tema of TEMAS) {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.screenshot({ path: `../../.playwright/backoffice-real/capturas-f5/roles-pendiente-${v.nombre}-${tema}.png`, animations: 'disabled' })
    }
  }
  await page.setViewportSize({ width: 1280, height: 900 })

  // --- B (otra persona, otra sesión, otro TOTP) aprueba
  const sb = await sesionDe(browser, b)
  await ir(sb.page, '/sistemas/roles-internos')
  await expect(sb.page.getByText(alto).first()).toBeVisible()
  await sb.page.getByRole('button', { name: 'Aprobar' }).first().click()
  await stepUp(sb.page, b, 'Aprobación sintética F5')
  await sb.page.getByRole('dialog').getByRole('button', { name: 'Aprobar cambio' }).click()
  await expect(sb.page.getByRole('dialog')).toBeHidden()
  await buscarRol(sb.page, alto)

  // --- cuentas de servicio: registrar y revocar
  await ir(page, '/sistemas/cuentas-de-servicio')
  await page.getByRole('button', { name: 'Registrar cuenta' }).first().click()
  const reg = page.getByRole('dialog')
  const nombre = `Servicio sintético F5 ${CUENTA.slice(-4)}`
  await reg.getByLabel(/Identificador de la cuenta/).fill(CUENTA)
  await reg.getByLabel('Nombre', { exact: true }).fill(nombre)
  await reg.getByLabel(/Vence el/).fill(new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10))
  await stepUp(page, a, 'Registro sintético F5')
  await reg.getByRole('button', { name: 'Registrar' }).click()
  await expect(page.getByText(nombre).first()).toBeVisible()
  await page.getByRole('button', { name: `Revocar` }).first().click()
  await stepUp(page, a, 'Revocación sintética F5')
  await page.getByRole('dialog').getByRole('button', { name: 'Revocar cuenta' }).click()
  await expect(page.getByRole('dialog')).toBeHidden()
  await expect(page.getByText('Revocada').first()).toBeVisible()
  for (const v of VIEWPORTS) {
    for (const tema of TEMAS) {
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.screenshot({ path: `../../.playwright/backoffice-real/capturas-f5/cuentas-revocada-${v.nombre}-${tema}.png`, animations: 'disabled' })
    }
  }

  const deLasPantallas = (m: string[]) => m.filter((r) => /\/(roles|permisos|cuentas-servicio|sesiones\/desafios)/.test(r))
  // Esperado y declarado: la auto-aprobación de A responde 422 (AP-CU135-12); no es un fallo de la pantalla.
  const propias = deLasPantallas(vigia.malas)
  expect(propias).toHaveLength(1)
  expect(propias[0]).toMatch(/^422 POST .*\/solicitudes\/.*\/aprobacion$/)
  expect(deLasPantallas(sb.vigia.malas)).toEqual([])
  expect(vigia.errores.filter((e) => !/Failed to load resource/.test(e))).toEqual([])
})
