import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-100 · el mes en cierre y el mes que todavía no terminó, en 3 viewports × 2 temas. Red simulada declarada (regla 65): el
 * contrato es erp 1.1.0; el cierre en tres pasos lo prueba CU100CierreEnTresPasosTest (PostgreSQL). Datos sintéticos.
 */
const EJERCICIO = 'e1400000-0000-4000-8000-000000000e26'
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const mes = (n: number, estado: string, fin: string, cierre: Record<string, unknown> = {}) => ({
  periodoId: `e1400000-0000-4000-8000-0000000000c${n}`, mes: n, estado, fechaInicio: `2026-0${n}-01`, fechaFin: fin,
  cerradoEn: null, totalDebe: null, totalHaber: null, ...cierre,
})
const ENERO = mes(1, 'CERRADO', '2026-01-31', { cerradoEn: '2026-02-02T14:00:00Z', totalDebe: '1500.00', totalHaber: '1500.00' })

const FEBRERO = mes(2, 'CERRADO', '2026-02-28', { cerradoEn: '2026-03-02T14:00:00Z', totalDebe: '900.00', totalHaber: '900.00' })
const MARZO = mes(3, 'ABIERTO', '2026-03-31')
const CASOS = [
  { nombre: 'periodo-en-cierre', periodos: [ENERO, mes(2, 'EN_CIERRE', '2026-02-28'), MARZO], aviso: 'Se está cerrando este período', botones: 1 },
  { nombre: 'periodo-sin-terminar', periodos: [ENERO, FEBRERO, MARZO], aviso: 'El mes todavía no terminó', botones: 0 },
]

for (const viewport of VIEWPORTS) {
  for (const { tema, caso } of (['light', 'dark'] as const).flatMap((t) => CASOS.map((c) => ({ tema: t, caso: c })))) {
    test(`${caso.nombre} ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await page.route('**/erp/periodos/vigente', (r) => r.fulfill({ json: {
        periodoId: 'e1400000-0000-4000-8000-0000000000c3', ejercicioId: EJERCICIO, anio: 2026, mes: 3, estado: 'ABIERTO', fechaInicio: '2026-03-01', fechaFin: '2026-03-31',
      } }))
      await page.route('**/erp/ejercicios?**', (r) => r.fulfill({ json: { items: [], proximoAntesDeAnio: null } }))
      await page.route(`**/erp/ejercicios/${EJERCICIO}/periodos`, (r) => r.fulfill({ json: { ejercicioId: EJERCICIO, anio: 2026, estado: 'ABIERTO', periodos: caso.periodos } }))
      await iniciarSesionDePrueba(page, ['CONTABILIDAD_ERP_CERRAR', 'CONTABILIDAD_ERP_REPORTES'])

      await navegarSinRecargar(page, `/contabilidad/periodo/${EJERCICIO}`)
      await expect(page.getByText(caso.aviso)).toBeVisible()
      await expect(page.getByRole('button', { name: 'Cerrar el período' })).toHaveCount(caso.botones)
      expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/e14/${caso.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      expect(errores, 'consola sin errores').toEqual([])
    })
  }
}
