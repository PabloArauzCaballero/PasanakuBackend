import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-230 (diferencias del libro) y CU-193 (reportes del período) · prueba visual en 3 anchos × 2 temas.
 * **Backend simulado, declarado**: `page.route` con datos SINTÉTICOS y la forma de nucleo-financiero.yaml. Prueba diseño y
 * consola; el comportamiento lo prueban `CU230*Test` y `CU193ReportesTest`. Capturas en `.playwright/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const CONTROL = {
  control: {
    corridoEn: '2026-12-25T08:50:00Z', comparaciones: 3, distintas: 1, sinDato: 1,
    resultados: [
      { comparacion: 'MASA', clave: 'PERSONAS', moneda: 'BOB', segunLibro: '184250.00', segunOrigen: '184260.00', resultado: 'DISTINTO', confirmada: true },
      { comparacion: 'CUSTODIA', clave: 'BANCO', moneda: 'BOB', segunLibro: '500.00', resultado: 'SIN_DATO', confirmada: false },
    ],
  },
}
const CASOS = { items: [{ casoId: 'aaaaaaaa-0000-4000-8000-000000000001', comparacion: 'MASA', clave: 'PERSONAS', moneda: 'BOB', diferenciaAlAbrir: '-10.00', estado: 'ABIERTO', abiertoEn: '2026-12-25T08:50:00Z', pasos: [{ paso: 'ABIERTO', ocurridoEn: '2026-12-25T08:50:00Z' }] }] }
const PANTALLAS = [
  { nombre: 'diferencias', url: '/contabilidad/diferencias', titulo: /Diferencias/, espera: /Hay 1 diferencia/, control: CONTROL, casos: CASOS },
  { nombre: 'diferencias-sin-corrida', url: '/contabilidad/diferencias', titulo: /Diferencias/, espera: /El control todavía no corrió/, control: {}, casos: { items: [] } },
  { nombre: 'libro-reportes', url: '/contabilidad/asientos?desde=2026-12-01&hasta=2026-12-31&cuentaCodigo=1.1.01', titulo: /Libro de asientos/, espera: /sumas y saldos/i, control: {}, casos: { items: [] } },
] as const

for (const p of PANTALLAS) {
  for (const v of VIEWPORTS) {
    for (const tema of ['light', 'dark'] as const) {
      test(`${p.nombre} — ${v.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error') errores.push(m.text())
        })
        await page.route((u) => u.pathname.startsWith('/api/') && u.pathname.includes('/contabilidad/'), (r) => {
          const ruta = new URL(r.request().url()).pathname
          const cuerpo = ruta.endsWith('/control-diario') ? p.control : ruta.endsWith('/casos') ? p.casos : { items: [] }
          return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
        })
        await page.setViewportSize({ width: v.width, height: v.height })
        await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
        await iniciarSesionDePrueba(page, ['CONTABILIDAD_LIBRO_LEER', 'CONTABILIDAD_ERP_REPORTES', 'AUDITORIA_LEER'])
        await navegarSinRecargar(page, p.url)
        await expect(page.getByRole('heading', { level: 1, name: p.titulo })).toBeVisible()
        await expect(page.getByText(p.espera).first()).toBeVisible()
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
        await page.screenshot({ path: `../../.playwright/backoffice/visual/cierre-contabilidad/${p.nombre}.${v.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores').toEqual([])
      })
    }
  }
}
