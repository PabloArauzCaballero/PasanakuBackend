import { expect, test } from '@playwright/test'
import { afirmarRed, vigilarRed } from './apoyo/red'

/**
 * L2 · «Mi perfil → Autenticador»: from the user menu, the operator proves the current code and activates a new
 * authenticator with its QR and first code.
 *
 * DECLARED TEST DOUBLE (rule 65): Prism (`@aportaya/simulado`) answers `iniciarRotacionTotp` with its contract
 * example (SYNTHETIC seed). The session restore, the TOTP status and the confirmation are answered here, plus one
 * AP-CU04-11 on purpose to exercise the ADR-038 §5 cooldown message. Verified
 * against the double, not against the real identity service.
 */
const CAPTURAS = '../../.playwright/l2-capturas'
const TOKEN = `e2e.${Buffer.from(JSON.stringify({ permisos: [], rol: 'oficial', sub: 'e2e-l2-perfil' })).toString('base64url')}.firma`

test.describe('L2 · Mi perfil → Autenticador', () => {
  test('rota el autenticador: código actual, QR nuevo y primer código', async ({ page }) => {
    const red = vigilarRed(page)
    let rotaciones = 0
    await page.route('**/api/v1/sesion/refrescar', (r) => r.fulfill({ status: 200, json: { acceso: TOKEN, permisos: [], rol: 'oficial' } }))
    await page.route('**/api/v1/sesion/factores/totp', (r) => r.fulfill({ status: 200, json: { confirmado: true } }))
    await page.route('**/api/v1/sesion/factores/totp/rotacion', (r) => {
      rotaciones++
      // The first attempt hits the cooldown of an assisted re-enrolment; the second one goes to Prism.
      if (rotaciones === 1) return r.fulfill({ status: 422, json: { codigo: 'AP-CU04-11', mensaje: 'enfriamiento', trazaId: 'e2e' } })
      return r.continue()
    })
    // `confirmarEnrolamientoTotp` declares `security: bearerAuth`, a scheme identidad.yaml never defines: Prism answers 401
    // to it whatever the token (pre-existing contract defect, reported). Answered here with the contract's 200 shape.
    await page.route('**/api/v1/sesion/factores/totp/*/confirmacion', (r) =>
      r.fulfill({ status: 200, json: { factorId: 'a122fa23-f3f5-4dcd-82d7-a7ee951857f0', confirmadoEn: new Date().toISOString() } }),
    )

    await page.goto('/tablero')
    await expect(page.locator('#contenido')).toBeVisible()
    await page.getByRole('button', { name: /^Cuenta:/ }).click()
    await page.getByRole('menuitem', { name: 'Mi perfil' }).click()
    await page.waitForURL(/\/perfil\/autenticador$/)
    await expect(page.getByText('Tu autenticador está activo')).toBeVisible()

    const actual = page.getByLabel('Código de 6 dígitos de tu autenticador actual')
    await actual.fill('287082')
    await page.getByRole('button', { name: 'Cambiar de autenticador' }).click()
    await expect(page.getByText('vas a poder cambiarlo cuando termine el plazo de espera')).toBeVisible()

    await actual.fill('287083')
    await page.getByRole('button', { name: 'Cambiar de autenticador' }).click()
    await expect(page.getByRole('img', { name: 'Código QR para registrar tu aplicación de autenticación' })).toBeVisible()
    await expect(page.getByText('Tu autenticador actual sigue funcionando hasta que confirmes el nuevo.')).toBeVisible()
    await page.screenshot({ path: `${CAPTURAS}/perfil-rotacion-qr-escritorio-claro.png`, fullPage: true })

    await page.getByLabel('Código de 6 dígitos que muestra tu aplicación').fill('112233')
    await page.getByRole('button', { name: 'Activar el autenticador nuevo' }).click()
    await expect(page.getByText('Autenticador cambiado')).toBeVisible()
    await page.screenshot({ path: `${CAPTURAS}/perfil-rotacion-listo-escritorio-claro.png`, fullPage: true })

    await afirmarRed(red, [
      { estado: 422, metodo: 'POST', ruta: /\/sesion\/factores\/totp\/rotacion$/, codigo: 'AP-CU04-11', motivo: 'enfriamiento de ADR-038 §5 a propósito' },
    ])
  })
})
