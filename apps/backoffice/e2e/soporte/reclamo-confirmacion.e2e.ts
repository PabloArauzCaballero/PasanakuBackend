import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { vigilarRed } from '../socios/doble-del-alta'
import { conReclamo, estadoInicial, instalarDoble, T4 } from './doble-de-soporte'

/**
 * CU-162 en el navegador: otra persona confirma con su segundo factor. Backend e identidad **simulados** (declarado); la
 * atadura y la precondición reales las prueban `conversaciones` e `identidad`.
 */
for (const [nombre, ancho, alto] of [['escritorio', 1280, 900], ['movil', 390, 844]] as const) {
  test(`reclamo de entrega · quien confirma sin atender tickets firma y confirma (${nombre})`, async ({ page }) => {
    const consola: string[] = []
    page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) consola.push(m.text()) })
    const red = vigilarRed(page)
    await page.setViewportSize({ width: 1280, height: 900 })
    const e = estadoInicial()
    conReclamo(e)
    e.tickets.find((t) => t.ticketId === T4)!['propuestaDeResolucion'] = { resolucion: 'NEGOCIO', motivo: 'Las fotos muestran la entrega.', esMia: false, propuestaEn: new Date().toISOString() }
    await instalarDoble(page, e)
    const desafios: unknown[] = []
    await page.route('**/api/v1/sesiones/desafios', (r) => {
      desafios.push(r.request().postDataJSON())
      return r.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify({ desafioId: 'd1', expiraEn: '2099-01-01T00:00:00Z', tipoDeFactor: 'TOTP' }) })
    })
    await page.route('**/api/v1/sesiones/desafios/d1/verificacion', (r) =>
      r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ evidencia: 'evidencia-sintetica', expiraEn: '2099-01-01T00:00:00Z', jti: 'j1' }) }))
    await iniciarSesionDePrueba(page, ['RECLAMO_DE_ENTREGA_CONFIRMAR', 'REVERSO_AUTORIZAR'], 'RIESGOS')
    await page.setViewportSize({ width: ancho, height: alto })
    await navegarSinRecargar(page, `/soporte/tickets/${T4}`)

    await expect(page.getByText('Las fotos muestran la entrega.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Tomar ticket' })).toHaveCount(0)
    await page.getByRole('button', { name: 'Confirmar', exact: true }).click()
    const dialogo = page.getByRole('dialog')
    await dialogo.getByRole('button', { name: 'Confirmar la decisión' }).click()
    await expect(dialogo.getByText('6 dígitos de tu segundo factor.')).toBeVisible()
    expect(e.escritos).toEqual([])
    await page.screenshot({ path: `../../.playwright/reclamo-${nombre}.png` })

    await dialogo.locator('ap-campo-otp input').first().pressSequentially('123456')
    await dialogo.getByRole('button', { name: 'Confirmar la decisión' }).click()
    await expect(dialogo).toBeHidden()
    await expect(page.getByText('Resuelto a favor del negocio')).toBeVisible()
    expect(desafios).toEqual([{ proposito: 'ADMIN', audiencia: 'aportaya-conversaciones', acto: 'CONFIRMAR_RECLAMO_DE_ENTREGA', recurso: '00000000-0000-4000-8000-0000000000d1', monto: '150.00', moneda: 'BOB' }])
    expect(e.escritos).toEqual([{ ruta: 'POST /tickets/:id/reclamo-de-entrega/confirmacion', cuerpo: { decision: 'CONFIRMAR', resolucion: 'NEGOCIO', evidenciaMfa: 'evidencia-sintetica' } }])
    await page.screenshot({ path: `../../.playwright/reclamo-${nombre}-resuelto.png` })
    expect(consola).toEqual([])
    expect(red).toEqual([])
  })
}
