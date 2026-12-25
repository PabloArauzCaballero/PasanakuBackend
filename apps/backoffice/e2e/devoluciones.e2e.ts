import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-14 y CU-19 · Devoluciones y pedir un reverso desde el libro, en 3 anchos × 2 temas y con teclado. **Backend simulado,
 * declarado**: datos SINTÉTICOS con la forma de los contratos. El comportamiento lo prueban `CU14*Test` y `CU19ListadoTest`.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const id = (n: number) => `aaaaaaaa-0000-4000-8000-${String(n).padStart(12, '0')}`
const hace = (dias: number) => new Date(Date.now() - dias * 86_400_000).toISOString()
const reverso = (n: number, cambios: object) => ({
  id: id(n), transaccionOriginalId: id(100 + n), tipoDeTransaccion: 'RECARGA', obligacionId: null, tipo: 'ERROR_OPERATIVO', motivo: 'El proveedor cobró dos veces la misma orden y la persona reclamó.',
  importe: { monto: '1240.50', moneda: 'BOB' }, estado: 'SOLICITADA', solicitadaPor: id(701), solicitadaEn: hace(3), restitucionPendiente: false, ...cambios,
})
const REVERSOS = {
  items: [
    reverso(1, {}),
    reverso(2, { obligacionId: id(52), impedimento: 'CUOTA_CON_QR', importe: { monto: '300.00', moneda: 'BOB' } }),
    reverso(3, { estado: 'EJECUTADA', obligacionId: id(53), transaccionReversoId: id(63), resueltaPor: id(702), resueltaEn: hace(1) }),
    reverso(4, { estado: 'RECHAZADA', resueltaPor: id(702), resueltaEn: hace(2), motivoRechazo: 'El cobro estaba bien hecho: eran dos órdenes distintas.' }),
    reverso(5, { estado: 'EJECUTADA', solicitadaPor: null, resueltaPor: id(702), resueltaEn: hace(40), solicitadaEn: hace(41), restitucionPendiente: true }),
  ],
  proximoAntesDe: hace(41), proximoAntesDeId: id(5),
}
const reembolso = (n: number, cambios: object) => ({
  reembolsoId: id(n), pagoId: id(200 + n), obligacionId: id(300 + n), motivo: 'DUPLICADO', monto: '80.00', moneda: 'BOB', estado: 'EJECUTADO',
  solicitadoPor: id(703), solicitadoEn: hace(6), resueltoPor: id(702), resueltoEn: hace(5), porLaBilletera: true, ...cambios,
})
const REEMBOLSOS = { items: [reembolso(11, {}), reembolso(12, { porLaBilletera: false, motivo: 'GRUPO_CANCELADO' })] }
const OPERACION = {
  clase: 'RECARGA', operacionId: id(1), situacion: 'ASENTADA', asiento: { asientoId: id(9), numero: 9 },
  movimientos: [{ transaccionId: id(1), secuencia: 1, tipo: 'RECARGA', importe: { monto: '1240.50', moneda: 'BOB' }, ocurridoEn: hace(1), situacion: 'ASENTADA', clase: 'RECARGA', operacionId: id(1), asiento: { asientoId: id(9), numero: 9 } }],
  reverso: { transaccionOriginalId: id(1) },
}
const CON_QR = { ...OPERACION, clase: 'APORTE', reverso: { transaccionOriginalId: id(1), impedimento: 'CUOTA_CON_QR' } }
const PERMISOS = ['CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_REPORTES', 'REVERSO_SOLICITAR']

type Ruta = [RegExp, unknown, number?]
async function abrir(page: Page, url: string, rutas: Ruta[], v: { width: number; height: number }, tema: 'light' | 'dark' = 'light'): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
  })
  for (const [patron, cuerpo, status] of rutas) await page.route((u) => u.pathname.startsWith('/api/') && patron.test(u.href), (r) => r.fulfill({ status: status ?? 200, contentType: 'application/json', body: JSON.stringify(cuerpo) }))
  await page.setViewportSize(v)
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, url)
  return errores
}

const PANTALLAS: { nombre: string; url: string; espera: RegExp; rutas: Ruta[]; dialogo?: boolean }[] = [
  { nombre: 'devoluciones', url: '/contabilidad/devoluciones', espera: /quedó una deuda/, rutas: [[/billetera\/reversos/, REVERSOS], [/pagos\/reembolsos/, REEMBOLSOS]] },
  { nombre: 'devoluciones-vacias', url: '/contabilidad/devoluciones', espera: /Todavía no se pidió ningún reverso/, rutas: [[/billetera\/reversos/, { items: [] }], [/pagos\/reembolsos/, { items: [] }]] },
  { nombre: 'devoluciones-una-falla', url: '/contabilidad/devoluciones', espera: /No pudimos cargar los reversos/, rutas: [[/billetera\/reversos/, { codigo: 'X', trazaId: 'traza-visual' }, 500], [/pagos\/reembolsos/, REEMBOLSOS]] },
  { nombre: 'operacion-con-qr', url: `/contabilidad/operaciones/APORTE/${id(1)}`, espera: /No se puede pedir un reverso/, rutas: [[/contabilidad\/operaciones/, CON_QR]] },
  { nombre: 'pedir-reverso', url: `/contabilidad/operaciones/RECARGA/${id(1)}`, espera: /Pedir un reverso/, dialogo: true, rutas: [[/contabilidad\/operaciones/, OPERACION]] },
]

for (const p of PANTALLAS) {
  for (const v of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`${p.nombre} — ${v.nombre} × ${tema}`, async ({ page }) => {
        const errores = await abrir(page, p.url, p.rutas, v, tema)
        await expect(page.getByText(p.espera).first()).toBeVisible()
        if (p.dialogo) {
          await page.getByRole('button', { name: 'Pedir un reverso' }).click()
          await page.getByRole('button', { name: 'Pedir el reverso' }).click()
          await expect(page.getByText('Contá qué pasó, con al menos 20 letras.')).toBeVisible()
        }
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `${process.env['CAPTURAS_DIR'] ?? '../../.playwright/backoffice/visual/devoluciones'}/${p.nombre}.${v.nombre}.${tema}.png`, fullPage: !p.dialogo })
        expect(errores, 'consola sin errores').toEqual([])
      })
    }
  }
}

test('se pide con el teclado, el foco queda en lo que se dijo y desde ahí se llega a Devoluciones', async ({ page }) => {
  await abrir(page, `/contabilidad/operaciones/RECARGA/${id(1)}`, [[/contabilidad\/operaciones/, OPERACION], [/billetera\/reversos/, { items: [] }], [/pagos\/reembolsos/, REEMBOLSOS]], VIEWPORTS[2])
  const cuerpos: unknown[] = []
  const claves: (string | undefined)[] = []
  await page.route((u) => u.pathname.endsWith('/billetera/reversos'), async (r) => {
    if (r.request().method() !== 'POST') return r.fallback()
    cuerpos.push(r.request().postDataJSON())
    claves.push(r.request().headers()['idempotency-key'])
    // El primer intento se corta: el segundo tiene que llevar la misma clave.
    return cuerpos.length === 1 ? r.fulfill({ status: 503, contentType: 'application/json', body: '{}' }) : r.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify({ solicitudId: id(9), estado: 'SOLICITADA' }) })
  })
  await page.getByRole('button', { name: 'Pedir un reverso' }).focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog', { name: 'Pedir un reverso' })).toBeVisible()
  await page.getByLabel('Tipo', { exact: true }).selectOption('ERROR_OPERATIVO')
  await page.getByLabel('Qué pasó').fill('El proveedor cobró dos veces la misma orden')
  await page.getByRole('button', { name: 'Pedir el reverso' }).press('Enter')
  await expect(page.getByRole('dialog').getByRole('alert')).toBeVisible()
  await expect(page.getByLabel('Qué pasó')).toHaveValue('El proveedor cobró dos veces la misma orden')
  await page.getByRole('button', { name: 'Pedir el reverso' }).press('Enter')
  const listo = page.getByText('Listo: el reverso quedó pedido.')
  await expect(listo).toBeFocused()
  expect(cuerpos).toHaveLength(2)
  expect(claves[0]).toBeTruthy()
  expect(claves[1]).toBe(claves[0])
  await page.getByRole('link', { name: 'Ver en Devoluciones' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Devoluciones' })).toBeVisible()
})
