import { randomUUID } from 'node:crypto'
import { expect, type Browser, type Page } from '@playwright/test'

const ERP = 'http://127.0.0.1:8087'
const EMISOR = 'http://127.0.0.1:9099'

export type Persona = { id: string; permisos: readonly string[] }
/** Los usuarios existen en la base: sus ids llegan en ERP_REAL_PERSONAS, separados por coma. */
export function personas(cuantas: number): string[] {
  const ids = (process.env['ERP_REAL_PERSONAS'] ?? '').split(',').filter(Boolean)
  if (ids.length < cuantas) throw new Error(`ERP_REAL_PERSONAS necesita ${cuantas} usuarios sinteticos de la base`)
  return ids
}

export async function token(p: Persona): Promise<string> {
  const r = await fetch(`${EMISOR}/token?sub=${p.id}&rol=CONTABILIDAD&permisos=${p.permisos.join(',')}`)
  return ((await r.json()) as { token: string }).token
}

/** Pide al ERP como esa persona. Devuelve el estado y el cuerpo sin interpretar: un rechazo también es un resultado. */
export async function pedir(p: Persona, metodo: string, ruta: string, cuerpo?: unknown, clave: string = randomUUID()): Promise<{ estado: number; json: Record<string, unknown> }> {
  const r = await fetch(ERP + ruta, {
    method: metodo,
    headers: { authorization: `Bearer ${await token(p)}`, 'content-type': 'application/json', ...(metodo === 'POST' ? { 'Idempotency-Key': clave } : {}) },
    ...(cuerpo === undefined ? {} : { body: JSON.stringify(cuerpo) }),
  })
  const texto = await r.text()
  return { estado: r.status, json: texto ? (JSON.parse(texto) as Record<string, unknown>) : {} }
}

export async function bien(p: Persona, metodo: string, ruta: string, cuerpo?: unknown): Promise<Record<string, unknown>> {
  const r = await pedir(p, metodo, ruta, cuerpo)
  expect(r.estado, `${metodo} ${ruta}: ${JSON.stringify(r.json)}`).toBeLessThan(300)
  return r.json
}

/** Una persona en su propio navegador, ya en la pantalla. El ingreso devuelve un token firmado que el ERP valida. */
export async function abrirComo(navegador: Browser, p: Persona, ruta: string): Promise<{ page: Page; errores: string[] }> {
  const page = await (await navegador.newContext()).newPage()
  const errores: string[] = []
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route('**/ingreso', async (r) => {
    const respuesta = await r.fetch()
    await r.fulfill({ response: respuesta, body: (await respuesta.text()).replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  }, { times: 1 })
  const acceso = await token(p)
  await page.route('**/api/v1/sesiones', (r) => {
    const conFactor = Boolean((r.request().postDataJSON() as { factor?: unknown }).factor)
    return r.fulfill({ status: 200, json: { sesionId: randomUUID(), expiraEn: new Date(Date.now() + 3_600_000).toISOString(), requiereFactorAdicional: !conFactor, dispositivoConfiable: conFactor, ...(conFactor ? { tokenAcceso: acceso } : {}) } })
  })
  await page.route('**/sesion/factores/totp', (r) => r.fulfill({ status: 200, json: { confirmado: true } }))
  await page.goto('/ingreso')
  await page.getByLabel('Correo o teléfono').fill('71234567')
  await page.getByLabel('Contraseña', { exact: true }).fill('contrasena-e2e')
  await page.getByRole('button', { name: 'Continuar' }).click()
  await page.getByLabel(/Código (de verificación|del autenticador|del correo)/).fill('123456')
  await page.waitForURL(/\/tablero$/)
  await page.evaluate((r) => {
    history.pushState({}, '', r)
    window.dispatchEvent(new PopStateEvent('popstate'))
  }, ruta)
  return { page, errores }
}

/**
 * Cincuenta filas por página. Las corridas dejan documentos de la misma fecha: con diez, el nuevo puede quedar en la
 * segunda. Con más de cincuenta también: estas pruebas se corren sobre una base recién armada. Espera el filtro propio de la tabla para no tocar la de la pestaña anterior.
 */
export async function masFilas(page: Page, filtro: string): Promise<void> {
  await expect(page.getByLabel(filtro)).toBeVisible()
  await page.getByLabel('Filas por página').selectOption('50')
}
