import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-07 · prueba visual de los derechos sobre datos personales en 3 viewports × 2 temas y sus estados.
 * **Backend simulado, declarado**: `page.route` responde datos SINTÉTICOS con la forma de auditoria.yaml 1.1.0. Prueba
 * diseño, estados y consola; no el servicio. Capturas en `.playwright/backoffice/visual/derechos-de-datos/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const id = (n: number) => `07000000-0000-4000-8000-${String(n).padStart(12, '0')}`
const fila = (n: number, cambios: object) => ({ solicitudId: id(n), titularEnmascarado: `****${4100 + n}`, tipo: 'ACCESO', estado: 'RECIBIDA', recibidaEn: '2026-12-24T12:00:00Z', vence: '2999-01-15T23:59:59-04:00', esperaConfirmacion: false, borradoAprobado: false, ...cambios })
const COLA = { items: [fila(1, { vence: '2026-01-15T23:59:59-04:00', tipo: 'RECTIFICACION' }), fila(2, { tipo: 'CANCELACION', estado: 'EN_PROCESO', esperaConfirmacion: true }), fila(3, {}), fila(4, { tipo: 'CANCELACION', estado: 'EN_PROCESO', borradoAprobado: true, esperaConfirmacion: false })] }
const RESPUESTAS = [
  { respuesta: 'CUMPLIDO', resultado: 'ATENDIDA', texto: 'Corregimos lo que pediste.' },
  { respuesta: 'EN_PARTE_SIN_RESPALDO', resultado: 'PARCIAL', texto: 'Corregimos lo que pudimos comprobar. Para el resto, hacé otro pedido y contanos con qué documento lo respaldás.' },
  { respuesta: 'SIN_RESPALDO', resultado: 'RECHAZADA', texto: 'No pudimos comprobar lo que pediste corregir. Hacé otro pedido y contanos con qué documento lo respaldás.' },
  { respuesta: 'YA_ESTABA_ASI', resultado: 'RECHAZADA', texto: 'Lo revisamos y ya está como lo pediste: no hizo falta cambiar nada.' },
]
const PENDIENTES = [{ respuesta: 'CUENTA_CON_PENDIENTES', resultado: 'RECHAZADA', texto: 'Para borrar tus datos, tu cuenta no puede tener saldo, deudas ni grupos activos. Resolvelo y volvé a pedirlo.' }]
const detalle = (cambios: object) => ({ solicitudId: id(1), titularId: id(900), tipo: 'RECTIFICACION', descripcion: 'Mi segundo apellido está mal escrito: le falta una letra.', estado: 'RECIBIDA', recibidaEn: '2026-12-24T12:00:00Z', vence: '2999-01-15T23:59:59-04:00', esPropia: false, propuestoPorVos: false, borradoAprobado: false, borradoHabilitado: true, retenidoPorLey: [], esperaConfirmacion: false, respuestasPosibles: RESPUESTAS, ...cambios })
const PROPUESTO = { esperaConfirmacion: true, respuestasPosibles: PENDIENTES, tipo: 'CANCELACION', descripcion: 'Ya no uso la aplicación y quiero que borren mis datos.', estado: 'EN_PROCESO', motivoDelBorrado: 'Sin saldo, sin deudas y sin grupos activos al 24 de diciembre.', ultimaActividad: '2026-01-15', retenidoPorLey: ['pago (Código de Comercio art. 52; respaldo de reclamos del consumidor financiero)', 'transaccion_billetera (Código de Comercio art. 52 — libros y registros contables por 5 años)'] }
const ERROR = { codigo: 'AP-VAL-01', mensaje: 'x', trazaId: 'traza-visual' }
const ESTADOS = [
  { nombre: 'cola', ruta: '', respuesta: [200, COLA], espera: /Falta la segunda firma/ },
  { nombre: 'cola-vacia', ruta: '', respuesta: [200, { items: [] }], espera: /No hay pedidos por atender/ },
  { nombre: 'cola-error', ruta: '', respuesta: [422, ERROR], espera: /Volver a intentar/ },
  { nombre: 'cargando', ruta: `/${id(1)}`, respuesta: null, espera: /Derechos sobre datos personales/ },
  { nombre: 'responder', ruta: `/${id(1)}`, respuesta: [200, detalle({})], espera: /le falta una letra/, tocar: 'Responder y cerrar' },
  { nombre: 'elegida', ruta: `/${id(1)}`, respuesta: [200, detalle({})], espera: /le falta una letra/, elegir: 'No se pudo comprobar' },
  { nombre: 'borrar', ruta: `/${id(1)}`, respuesta: [200, detalle({ tipo: 'CANCELACION', respuestasPosibles: PENDIENTES })], espera: /Proponer el borrado/, tocar: 'Proponer el borrado' },
  { nombre: 'confirmar', ruta: `/${id(1)}`, respuesta: [200, detalle(PROPUESTO)], espera: /Otra persona propuso/ },
  { nombre: 'aprobado', ruta: `/${id(1)}`, respuesta: [200, detalle({ ...PROPUESTO, borradoAprobado: true, esperaConfirmacion: false })], espera: /Dos personas aprobaron/ },
] as const

async function responder(page: Page, respuesta: readonly [number, unknown] | null): Promise<void> {
  await page.route(/\/auditoria\/derechos/, async (r) => {
    if (respuesta) await r.fulfill({ status: respuesta[0], contentType: 'application/json', body: JSON.stringify(respuesta[1]) })
  })
}

for (const estado of ESTADOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`derechos ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/422/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await responder(page, estado.respuesta)
        await iniciarSesionDePrueba(page, ['DERECHOS_DATOS_ATENDER'])
        await navegarSinRecargar(page, `/cumplimiento/derechos${estado.ruta}`)
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        if ('elegir' in estado) await page.getByRole('radio', { name: estado.elegir }).check()
        if ('tocar' in estado) await page.getByRole('button', { name: estado.tocar, exact: true }).first().click()
        await page.screenshot({ path: `../../.playwright/backoffice/visual/derechos-de-datos/${estado.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza a lo ancho').toBeLessThanOrEqual(0)
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
