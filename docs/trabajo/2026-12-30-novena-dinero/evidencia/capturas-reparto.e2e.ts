import { expect, test } from '@playwright/test'

const EVIDENCIA = '../../docs/trabajo/2026-12-30-novena-dinero/evidencia'
const permisos = ['ver:operacion', 'REPARTO_RECARGOS_PREPARAR', 'REPARTO_RECARGOS_AUTORIZAR']
const TOKEN = `e2e.${Buffer.from(JSON.stringify({ permisos, rol: 'OPERADOR', sub: 'e2e' })).toString('base64url')}.firma`
const VIEWPORTS = [['movil', 390, 844], ['tablet', 834, 1194], ['escritorio', 1440, 900]] as const

for (const [nombre, width, height] of VIEWPORTS) {
  for (const tema of ['claro', 'oscuro'] as const) {
    test(`reparto ${nombre} ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('pageerror', (e) => errores.push(e.message))
      await page.setViewportSize({ width, height })
      await page.emulateMedia({ colorScheme: tema === 'oscuro' ? 'dark' : 'light', reducedMotion: 'reduce' })
      await page.route('**/sesion/refrescar', (r) => r.fulfill({ status: 200, json: { acceso: TOKEN, permisos, rol: 'OPERADOR' } }))
      // Respuestas simuladas: acá se mira la pantalla, no el servidor.
      await page.route('**/garantia/fondos/*/reparto-de-recargos', (r) => r.fulfill({ status: 200, json: { monto: '42.50' } }))
      await page.route('**/reparto-de-recargos/autorizacion', (r) =>
        r.fulfill({ status: 422, contentType: 'application/problem+json', json: { codigo: 'AP-CU29-08', mensaje: 'crudo', trazaId: 't' } }))
      const foto = (estado: string) => page.screenshot({ path: `${EVIDENCIA}/reparto-${estado}-${nombre}-${tema}.png`, fullPage: true })

      await page.goto('/operacion/recargos-sobrantes')
      const campo = page.locator('ap-campo input')
      await expect(campo).toBeVisible()
      await foto('inicial')
      await campo.fill('no-es-un-grupo')
      await page.getByRole('button', { name: /prepar/i }).click()
      await foto('mal-escrito')
      await campo.fill('11111111-1111-4111-8111-111111111111')
      await page.getByRole('button', { name: /prepar/i }).click()
      await foto('confirmar')
      await page.locator('.acciones ap-boton').first().locator('button').click()
      await expect(page.locator('ap-alerta')).toBeVisible()
      await foto('hecho')
      await page.getByRole('button', { name: /autoriz/i }).click()
      await page.locator('.acciones ap-boton').first().locator('button').click()
      await expect(page.locator('ap-alerta')).toContainText('con el mismo importe')
      await foto('rechazo')
      expect(errores).toEqual([])
    })
  }
}
