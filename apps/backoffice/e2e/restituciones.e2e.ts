import { expect, test, type Page } from '@playwright/test'
import { readFileSync } from 'node:fs'
import path from 'node:path'
import { leerCatalogoDeRoles } from '../src/app/nucleo/catalogo-de-roles.pruebas'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-245 · Restituciones con los permisos del cargo real, en 3 anchos × 2 temas y con teclado. **Backend simulado, declarado**:
 * datos SINTÉTICOS con la forma del contrato. El comportamiento lo prueban `CU245*Test` contra la base.
 */
const { tokenDe } = leerCatalogoDeRoles(readFileSync(path.resolve(__dirname, '../../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 780 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const id = (n: number) => `aaaaaaaa-0000-4000-8000-${String(n).padStart(12, '0')}`
const hace = (dias: number) => new Date(Date.now() - dias * 86_400_000).toISOString()
const bs = (monto: string) => ({ monto, moneda: 'BOB' })
const paso = (n: number, cambios: object) => ({
  id: id(n), tipo: 'PAGO', importe: bs('400.00'), motivo: 'La persona depositó una parte en ventanilla y mostró el recibo.', comprobante: `Recibo ${n}`, recibidoEn: '2026-12-20',
  estado: 'AUTORIZADO', solicitadoPor: id(701), solicitadoEn: hace(4), resueltoPor: id(702), resueltoEn: hace(3), asientoId: id(800 + n), cuotas: [], ...cambios,
})
const fila = (n: number, cambios: object) => ({
  reversoId: id(n), transaccionOriginalId: id(100 + n), tipoDeTransaccion: 'RECARGA', motivo: 'El proveedor cobró dos veces la misma orden y la persona reclamó.', importe: bs('1240.50'), falta: bs('1240.50'),
  desde: hace(12), cerrada: false, acuerdoAlDia: false, sePuedeCobrar: true, sePuedeAsumir: true, actos: [], ...cambios,
})
const ACUERDO = paso(12, { tipo: 'ACUERDO', importe: bs('1240.50'), recibidoEn: null, asientoId: null, toleranciaDias: 5, cuotas: [{ venceEn: '2026-12-20', monto: '400.00' }, { venceEn: '2099-01-20', monto: '840.50' }] })
const DATOS = {
  items: [
    fila(1, { actos: [paso(11, { tipo: 'RECUPERADA', importe: bs('1240.50'), estado: 'SOLICITADO', resueltoPor: null, resueltoEn: null, asientoId: null })] }),
    fila(2, { falta: bs('840.50'), acuerdoAlDia: true, actos: [ACUERDO, paso(13, {})] }),
    fila(3, { sePuedeAsumir: false }),
  ],
}
const SIN_CUENTAS = { items: [fila(1, { sePuedeCobrar: false, sePuedeAsumir: false })] }

async function abrir(page: Page, cargo: string, cuerpo: unknown, status: number, v: { width: number; height: number }, tema: 'light' | 'dark' = 'light'): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/50[03]/.test(m.text())) errores.push(m.text())
  })
  await page.route((u) => u.pathname.endsWith('/contabilidad/restituciones'), (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))
  await page.setViewportSize(v)
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, tokenDe(cargo), cargo)
  await navegarSinRecargar(page, '/contabilidad/restituciones')
  return errores
}

const VISTAS = [
  { nombre: 'datos', cuerpo: DATOS, status: 200, espera: 'Acuerdo al día' },
  { nombre: 'formulario', cuerpo: DATOS, status: 200, espera: 'Acuerdo al día' },
  { nombre: 'sin-cuentas', cuerpo: SIN_CUENTAS, status: 200, espera: 'Todavía no se puede cerrar' },
  { nombre: 'vacio', cuerpo: { items: [] }, status: 200, espera: 'No falta cerrar ninguna.' },
  { nombre: 'error', cuerpo: { codigo: 'X', mensaje: 'crudo', trazaId: 'traza-visual' }, status: 500, espera: 'No pudimos cargar las restituciones.' },
] as const

for (const vista of VISTAS) {
  for (const v of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`${vista.nombre} — ${v.nombre} × ${tema}`, async ({ page }) => {
        const errores = await abrir(page, 'TESORERIA', vista.cuerpo, vista.status, v, tema)
        await expect(page.getByText(vista.espera).first()).toBeVisible()
        if (vista.nombre === 'formulario') {
          await page.getByRole('button', { name: 'Registrar un paso' }).last().click()
          await page.getByRole('dialog').getByLabel('Qué pasó', { exact: true }).selectOption('ACUERDO')
          await page.getByRole('button', { name: 'Agregar otro pago' }).click()
          await page.getByRole('button', { name: 'Registrar', exact: true }).click()
          await expect(page.getByText('Completá la fecha y el importe de cada pago')).toBeVisible()
        }
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `${process.env['CAPTURAS_DIR'] ?? '../../.playwright/backoffice/visual/restituciones'}/${vista.nombre}.${v.nombre}.${tema}.png`, fullPage: vista.nombre !== 'formulario' })
        expect(errores, 'consola sin errores').toEqual([])
      })
    }
  }
}

test('se registra con el teclado; si se corta, el reintento lleva la misma clave y el foco queda en lo que se dijo', async ({ page }) => {
  await abrir(page, 'TESORERIA', DATOS, 200, VIEWPORTS[2])
  const cuerpos: unknown[] = []
  const claves: (string | undefined)[] = []
  await page.route((u) => u.pathname.endsWith(`/contabilidad/restituciones/${id(2)}/actos`), async (r) => {
    cuerpos.push(r.request().postDataJSON())
    claves.push(r.request().headers()['idempotency-key'])
    return cuerpos.length === 1 ? r.fulfill({ status: 503, contentType: 'application/json', body: '{}' }) : r.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify(paso(14, { estado: 'SOLICITADO' })) })
  })
  await page.getByRole('button', { name: 'Registrar un paso' }).first().focus()
  await page.keyboard.press('Enter')
  const dialogo = page.getByRole('dialog', { name: 'Registrar un paso' })
  await expect(dialogo).toBeVisible()
  await dialogo.getByLabel('Qué pasó', { exact: true }).selectOption('PAGO')
  await dialogo.getByLabel('Importe', { exact: true }).fill('840,50')
  await dialogo.getByLabel('Fecha en que entró la plata').fill('2026-12-20')
  await dialogo.getByLabel('Constancia').fill('Recibo 88')
  await dialogo.getByLabel('Qué pasó y por qué').fill('Pagó lo que faltaba del acuerdo en ventanilla')
  const registrar = dialogo.getByRole('button', { name: 'Registrar', exact: true })
  await registrar.press('Enter')
  await expect(dialogo.getByRole('alert')).toBeVisible()
  await registrar.press('Enter')
  await expect(page.getByText('Quedó registrado. Falta que otra persona lo autorice.')).toBeFocused()
  expect(cuerpos[1]).toEqual({ tipo: 'PAGO', importe: bs('840.50'), recibidoEn: '2026-12-20', comprobante: 'Recibo 88', motivo: 'Pagó lo que faltaba del acuerdo en ventanilla' })
  expect(claves[0]).toBeTruthy()
  expect(claves[1]).toBe(claves[0])
})

test('Contabilidad autoriza o rechaza, y no registra ni corrige', async ({ page }) => {
  await abrir(page, 'CONTABILIDAD', DATOS, 200, VIEWPORTS[2])
  await expect(page.getByText('Acuerdo al día')).toBeVisible()
  for (const boton of ['Autorizar', 'Rechazar']) await expect(page.getByRole('button', { name: boton, exact: true })).toHaveCount(1)
  for (const boton of ['Registrar un paso', 'Corregir']) await expect(page.getByRole('button', { name: boton, exact: true })).toHaveCount(0)
})

test('Soporte no entra', async ({ page }) => {
  await abrir(page, 'SOPORTE', DATOS, 200, VIEWPORTS[2])
  await expect(page).not.toHaveURL(/restituciones/)
})
