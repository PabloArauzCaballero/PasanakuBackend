import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-08 · prueba visual del diálogo de revocar un acceso: dice que cierra las sesiones y no lo ofrece como opción. Servidor simulado. */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const

for (const viewport of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`revocar un acceso — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await iniciarSesionDePrueba(page, ['ver:sistemas', 'USUARIOS_INTERNOS_LEER', 'ACCESOS_ADMINISTRAR', 'USUARIOS_INTERNOS_GESTIONAR'])
      await navegarSinRecargar(page, '/sistemas/accesos')
      await page.getByRole('button', { name: /^Revocar/ }).first().click()
      const dialogo = page.getByRole('dialog')
      await expect(dialogo.getByText(/se cierran sus sesiones/)).toBeVisible()
      await expect(dialogo.getByRole('checkbox')).toHaveCount(0)
      await page.screenshot({ path: `../../.playwright/backoffice/visual/revocar-acceso/${viewport.nombre}-${tema}.png`, animations: 'disabled' })
      expect(errores).toEqual([])
    })
  }
}
