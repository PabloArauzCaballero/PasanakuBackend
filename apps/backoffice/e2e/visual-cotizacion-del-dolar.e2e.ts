import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * Condición 102 · prueba visual de la cotización del dólar en 3 viewports × 2 temas y sus estados.
 * **Backend simulado, declarado**: `page.route` responde datos SINTÉTICOS con la forma de tarifas.yaml 6.4.0. Prueba
 * diseño, estados y consola; no el servicio. Capturas en `.playwright/backoffice/visual/cotizacion-del-dolar/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const carga = (n: number, cambios: object) => ({ id: `10200000-0000-4000-8000-${String(n).padStart(12, '0')}`, fecha: '2026-12-24', bolivianosPorDolar: '6.970000', fuenteNombre: 'Boletín impreso (sintético)', fuenteUrl: 'https://ejemplo.invalid/boletin', estado: 'PEDIDA', pedidaPor: '10200000-0000-4000-8000-0000000000aa', pedidaEn: '2026-12-24T12:00:00Z', laPediVos: false, exigeMotivo: false, ...cambios })
const oficial = (sirveHasta: string) => ({ fecha: '2026-12-20', bolivianosPorDolar: '6.960000', sirveHasta })
const CARGAS = [carga(1, {}), carga(2, { fecha: '2026-12-23', laPediVos: true }), carga(3, { fecha: '2026-12-22', estado: 'AUTORIZADA', resueltaEn: '2026-12-22T14:00:00Z' }), carga(4, { fecha: '2026-12-21', estado: 'RECHAZADA', resueltaEn: '2026-12-21T14:00:00Z', motivoRechazo: 'El valor no coincide con el boletín de ese día.' })]
const CORREGIDAS = [carga(1, { bolivianosPorDolar: '0.697000', exigeMotivo: true, desvioPorciento: '-89.99' }), carga(5, { fecha: '2026-12-23', estado: 'AUTORIZADA', resueltaEn: '2026-12-23T16:00:00Z', corrigeId: carga(6, {}).id, motivoCorreccion: 'Se corrió la coma al cargarla.' }), carga(6, { fecha: '2026-12-23', bolivianosPorDolar: '0.697000', estado: 'REEMPLAZADA', exigeMotivo: true, desvioPorciento: '-89.99', motivoAutorizacion: 'Así figura en el boletín.', resueltaEn: '2026-12-23T14:00:00Z', reemplazadaEn: '2026-12-23T16:00:00Z' })]
const ESTADOS = [
  { nombre: 'datos', respuesta: [200, { oficial: oficial('2026-01-01'), cargadas: CARGAS }], espera: /La última oficial ya no sirve/ },
  { nombre: 'formulario', respuesta: [200, { oficial: oficial('2999-01-01'), cargadas: [] }], espera: /Nadie cargó una cotización/, abrir: 'Cargar una a mano' },
  { nombre: 'autorizar', respuesta: [200, { oficial: oficial('2026-01-01'), cargadas: CARGAS }], espera: /Espera autorización/, abrir: 'Autorizar' },
  { nombre: 'freno', respuesta: [200, { oficial: oficial('2999-01-01'), cargadas: CORREGIDAS }], espera: /Reemplazada/, abrir: 'Autorizar' },
  { nombre: 'corregir', respuesta: [200, { oficial: oficial('2999-01-01'), cargadas: CORREGIDAS }], espera: /Reemplazada/, abrir: 'Corregir' },
  { nombre: 'rechazar', respuesta: [200, { oficial: oficial('2026-01-01'), cargadas: CARGAS }], espera: /Espera autorización/, abrir: 'Rechazar' },
  { nombre: 'vacio', respuesta: [200, { cargadas: [] }], espera: /Todavía no hay ninguna/ },
  { nombre: 'error', respuesta: [422, { codigo: 'AP-VAL-01', mensaje: 'x', trazaId: 'traza-visual' }], espera: /Volver a intentar/ },
  { nombre: 'cargando', respuesta: null, espera: /Con esta cotización se miden/ },
] as const

async function responder(page: Page, ruta: RegExp, respuesta: readonly [number, unknown] | null): Promise<void> {
  await page.route(ruta, async (r) => {
    if (respuesta) await r.fulfill({ status: respuesta[0], contentType: 'application/json', body: JSON.stringify(respuesta[1]) })
  })
}

for (const estado of ESTADOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`cotización ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/422/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await responder(page, /\/tarifas\/cotizaciones-del-dolar$/, estado.respuesta)
        await responder(page, /\/uif\/operaciones\/sin-cotizacion$/, estado.nombre === 'error' ? [422, {}] : estado.nombre === 'datos' ? [200, { total: 7, dias: [{ fecha: '2026-12-22', cuantas: 4 }, { fecha: '2026-12-24', cuantas: 3 }] }] : estado.nombre === 'vacio' ? [422, {}] : estado.respuesta && [200, { total: 0, dias: [] }])
        await iniciarSesionDePrueba(page, ['TESORERIA_OPERAR'])
        await navegarSinRecargar(page, '/operacion/cotizacion-del-dolar')
        await expect(page.getByRole('heading', { level: 1, name: /Cotización del dólar/ })).toBeVisible()
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        if ('abrir' in estado) await page.getByRole('button', { name: estado.abrir, exact: true }).first().click()
        if (estado.nombre === 'formulario') await page.getByRole('button', { name: 'Pedir autorización' }).click()
        await page.screenshot({ path: `../../.playwright/backoffice/visual/cotizacion-del-dolar/${estado.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(desborde, 'la página no se desplaza a lo ancho').toBeLessThanOrEqual(0)
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
