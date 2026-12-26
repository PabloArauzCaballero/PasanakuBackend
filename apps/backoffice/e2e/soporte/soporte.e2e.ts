import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { vigilarRed } from '../socios/doble-del-alta'
import { escribeLaPersona, estadoInicial, instalarDoble, T1 } from './doble-de-soporte'

/** CU-161 en el navegador contra el **backend simulado** `doble-de-soporte.ts` (declarado). Consola y red vigiladas. */
const vigilar = (page: Page) => {
  const consola: string[] = []
  page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) consola.push(m.text()) })
  return { consola, red: vigilarRed(page) }
}
const dialogo = (page: Page) => page.getByRole('dialog')

test.describe('soporte · backoffice', () => {
  test('del menú a resolver: tomar, responder, anotar, repriorizar, resolver; y la nota no entra al hilo', async ({ page }) => {
    const v = vigilar(page)
    const e = await instalarDoble(page)
    await iniciarSesionDePrueba(page, ['TICKET_ATENDER'], 'SOPORTE')
    await page.getByRole('navigation').getByRole('link', { name: /Tickets|Soporte/ }).first().click()
    await expect(page.getByRole('heading', { level: 1, name: 'Tickets' })).toBeVisible()
    const filas = page.getByRole('list', { name: 'Tickets, lo que vence antes primero' }).getByRole('link')
    await expect(filas).toHaveCount(2)
    await expect(filas.first()).toContainText('Vencido hace')

    await page.getByLabel('Prioridad').selectOption('ALTA')
    await expect(filas).toHaveCount(1)
    expect(page.url()).toContain('prioridad=ALTA')
    await filas.first().focus()
    await page.keyboard.press('Enter')
    await expect(page.getByRole('heading', { level: 1, name: 'Pagué mi aporte y no aparece' })).toBeVisible()

    await page.getByRole('button', { name: 'Tomar ticket' }).click()
    await page.getByLabel('Tu respuesta a la persona').fill('Ya encontré tu pago, lo estoy acreditando.')
    await page.getByRole('button', { name: 'Enviar a la persona' }).dblclick()
    const hilo = page.getByRole('log', { name: 'Conversación con la persona' })
    await expect(hilo.getByText('Ya encontré tu pago')).toBeVisible()

    await page.getByLabel('Nueva nota interna').fill('Nota sintética: revisar con conciliación')
    await page.getByRole('button', { name: 'Guardar nota' }).click()
    await expect(page.getByRole('region', { name: 'Notas internas' }).getByText('Nota sintética')).toBeVisible()
    await expect(hilo.getByText('Nota sintética')).toHaveCount(0)

    escribeLaPersona(e, '¿Ya está?')
    await expect(hilo.getByText('¿Ya está?')).toBeVisible()
    await page.getByRole('button', { name: 'Esperar a la persona' }).click()
    await dialogo(page).getByRole('button', { name: 'Esperar a la persona' }).click()
    await expect(dialogo(page).getByText('Contale a la persona qué necesitás de ella.')).toBeVisible()
    await dialogo(page).getByLabel('Qué necesitamos de la persona').fill('¿Me pasás la hora del pago?')
    await dialogo(page).getByRole('button', { name: 'Esperar a la persona' }).click()
    await expect(dialogo(page)).toBeHidden()
    await expect(hilo.getByText('¿Me pasás la hora del pago?')).toBeVisible()

    await page.getByRole('button', { name: 'Resolver' }).click()
    await dialogo(page).getByRole('button', { name: 'Resolver' }).click()
    await expect(dialogo(page).getByText('Contale a la persona cómo se resolvió.')).toBeVisible()
    await dialogo(page).getByLabel('Qué le decimos a la persona').fill('Tu aporte ya figura como pagado.')
    await dialogo(page).getByRole('button', { name: 'Resolver' }).click()
    await expect(dialogo(page)).toBeHidden()
    await expect(hilo.getByText('Tu aporte ya figura como pagado.')).toBeVisible()

    expect(e.escritos.filter((x) => x.ruta === 'POST /tickets/:id/mensajes')).toHaveLength(1)
    expect(e.escritos.filter((x) => x.ruta === 'POST /tickets/:id/notas')).toHaveLength(1)
    expect(v.consola).toEqual([])
    expect(v.red).toEqual([])
  })

  test('en vivo: el mensaje de la persona aparece solo y el borrador no se pierde; el boleto no va en la URL', async ({ page }) => {
    const v = vigilar(page)
    const e = await instalarDoble(page)
    await iniciarSesionDePrueba(page, ['TICKET_ATENDER'], 'SOPORTE')
    await navegarSinRecargar(page, `/soporte/tickets/${T1}`)
    await page.getByRole('button', { name: 'Tomar ticket' }).click()
    const area = page.getByLabel('Tu respuesta a la persona')
    await area.fill('borrador sin enviar')
    await expect.poll(() => e.primerMarco).toContain('boleto-sintetico')
    expect(e.urlDelSocket).not.toContain('boleto-sintetico')
    escribeLaPersona(e, 'Sigo sin verlo, ¿me ayudan?')
    await expect(page.getByText('Sigo sin verlo, ¿me ayudan?')).toBeVisible()
    await expect(area).toHaveValue('borrador sin enviar')
    expect(v.consola).toEqual([])
    expect(v.red).toEqual([])
  })

  test('otro lo tomó antes: lo explica; el diálogo cierra con Escape y devuelve el foco', async ({ page }) => {
    const v = vigilar(page)
    const e = estadoInicial()
    e.fallar['POST /tickets/:id/toma'] = [409, 'AP-CU161-01']
    await instalarDoble(page, e)
    await iniciarSesionDePrueba(page, ['TICKET_ATENDER'], 'SOPORTE')
    await navegarSinRecargar(page, `/soporte/tickets/${T1}`)
    await page.getByRole('button', { name: 'Tomar ticket' }).click()
    await expect(page.getByRole('alert').filter({ hasText: 'Otro operador tomó este ticket recién.' })).toBeVisible()
    await page.getByRole('button', { name: 'Reasignar' }).click()
    await expect(dialogo(page)).toBeVisible()
    await page.keyboard.press('Escape')
    await expect(dialogo(page)).toBeHidden()
    await expect(page.getByRole('button', { name: 'Reasignar' })).toBeFocused()
    expect(v.consola).toEqual([])
    expect(v.red).toHaveLength(1)
  })

  test('sin TICKET_ATENDER no hay entrada de menú ni pantalla, y no se pide nada', async ({ page }) => {
    const e = await instalarDoble(page)
    await iniciarSesionDePrueba(page, ['PARTICIPANTES_LEER'], 'AUDITOR')
    await expect(page.getByRole('link', { name: 'Tickets', exact: true })).toHaveCount(0)
    await navegarSinRecargar(page, '/soporte/tickets')
    await expect(page.getByRole('heading', { level: 1, name: 'Tickets' })).toHaveCount(0)
    expect(e.listas).toEqual([])
  })

  test('la campana de quien atiende muestra el vencido que nadie tomó y abre el ticket; sin el permiso no se pide', async ({ page }) => {
    const v = vigilar(page)
    await instalarDoble(page)
    const pedidos: string[] = []
    const aviso = { id: '00000000-0000-4000-8000-0000000000d1', tipo: 'ALERTA', titulo: 'Ticket de soporte vencido', mensaje: 'SOP-ABCD2341 pasó su plazo y nadie lo tomó.', enlace: `/soporte/tickets/${T1}`, creadoEn: new Date().toISOString() }
    await page.route('**/api/v1/notificaciones/avisos-internos**', (r) => {
      pedidos.push(r.request().method())
      return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ totalNoLeidos: 1, elementos: [aviso] }) })
    })
    await iniciarSesionDePrueba(page, ['TICKET_ATENDER'], 'SOPORTE')
    await page.locator('ap-campana-de-notificaciones .disparador').click()
    const panel = page.getByRole('region', { name: 'Avisos del sistema' })
    await expect(panel.getByText('pasó su plazo y nadie lo tomó')).toBeVisible()
    await page.screenshot({ path: '../../.playwright/backoffice/visual/soporte/8-campana.png', animations: 'disabled' })
    await panel.getByRole('button', { name: 'Ver detalle' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Pagué mi aporte y no aparece' })).toBeVisible()
    expect(pedidos.length).toBeGreaterThan(0)
    expect(v.consola).toEqual([])
    expect(v.red).toEqual([])

    pedidos.length = 0
    await iniciarSesionDePrueba(page, ['PARTICIPANTES_LEER'], 'SOPORTE')
    await expect(page.getByRole('navigation').first()).toBeVisible()
    await expect(page.locator('ap-campana-de-notificaciones')).toHaveCount(0)
    expect(pedidos).toEqual([])
  })
})
