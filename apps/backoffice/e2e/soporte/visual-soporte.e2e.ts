import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { avisar, conReclamo, escribeLaPersona, estadoInicial, instalarDoble, T1, T4 } from './doble-de-soporte'

/** CU-161 · 3 viewports × 2 temas, movimiento reducido, **backend simulado**. Capturas en `.playwright/backoffice/visual/soporte/` (gitignored). */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 800 },
  { nombre: 'tablet', width: 768, height: 1024 },
  { nombre: 'escritorio', width: 1280, height: 800 },
] as const
const DIR = '../../.playwright/backoffice/visual/soporte'

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`soporte visual — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text()) })
      const foto = async (nombre: string, p: Page = page) => {
        const sobra = await p.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(sobra, `${nombre}: la página no se desborda a lo ancho`).toBeLessThanOrEqual(0)
        // Arriba de todo: la barra pegajosa quedaría estampada en el medio de la captura completa.
        await p.evaluate(() => window.scrollTo(0, 0))
        await p.screenshot({ path: `${DIR}/${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      const e = estadoInicial()
      await instalarDoble(page, e)
      await iniciarSesionDePrueba(page, ['TICKET_ATENDER', 'PARTICIPANTES_LEER', 'RESPUESTA_SOPORTE_EDITAR'], 'SOPORTE')

      await navegarSinRecargar(page, '/soporte/tickets?vista=TODOS')
      await expect(page.getByText('Pagué mi aporte y no aparece')).toBeVisible()
      await expect.poll(() => e.primerMarco).not.toBe('')
      avisar(e, { ...e.tickets[0]!, version: 5 })
      await expect(page.getByText('Hay cambios en la bandeja.')).toBeVisible()
      await foto('1-bandeja')
      await navegarSinRecargar(page, '/soporte/tickets?vista=MIOS')
      await expect(page.locator('ap-estado-vacio')).toBeVisible()
      await foto('2-vacia')
      e.fallar['GET /tickets'] = [500, 'AP-SISTEMA-01']
      await navegarSinRecargar(page, '/soporte/tickets?vista=SIN_ASIGNAR')
      await expect(page.getByText('No pudimos cargar los tickets.')).toBeVisible()
      await foto('3-error')

      e.primerMarco = ''
      await navegarSinRecargar(page, `/soporte/tickets/${T1}`)
      await expect(page.getByRole('button', { name: 'Tomar ticket' })).toBeVisible()
      await foto('4-sin-tomar')
      await page.getByRole('button', { name: 'Tomar ticket' }).click()
      await page.getByLabel('Tu respuesta a la persona').fill('¡Hola! Ya encontré tu pago y lo estoy acreditando. En unos minutos lo vas a ver.')
      await page.getByRole('button', { name: 'Enviar a la persona' }).click()
      await expect(page.getByRole('log').getByText('Ya encontré tu pago')).toBeVisible()
      escribeLaPersona(e, 'Gracias, espero entonces.')
      await expect(page.getByText('Gracias, espero entonces.')).toBeVisible()
      await page.getByLabel('Nueva nota interna').fill('El QR venció antes de que llegara el aviso del banco.')
      await page.getByRole('button', { name: 'Guardar nota' }).click()
      await expect(page.getByRole('region', { name: 'Notas internas' }).getByText('El QR venció')).toBeVisible()
      await foto('5-atendiendo')
      e.tickets.find((x) => x.ticketId === T1)!['cuentaSuspendida'] = true
      escribeLaPersona(e, '¿Por qué me suspendieron?')
      await page.getByRole('button', { name: 'Usar este texto' }).click()
      await expect(page.getByLabel('Tu respuesta a la persona')).toHaveValue(/no puedo darte detalles/)
      await foto('5b-suspendida')
      await page.getByLabel('Tu respuesta a la persona').fill('')
      await page.getByRole('button', { name: 'Reasignar' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Reasignar' }).click()
      await expect(page.getByRole('dialog').getByText('Elegí a quién se lo pasás.')).toBeVisible()
      await foto('6-reasignar')
      await page.keyboard.press('Escape')
      await page.getByRole('button', { name: 'Esperar a la persona' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Esperar a la persona' }).click()
      await expect(page.getByRole('dialog').getByText('Contale a la persona qué necesitás de ella.')).toBeVisible()
      await foto('7-esperar')
      await page.keyboard.press('Escape')

      conReclamo(e)
      await navegarSinRecargar(page, `/soporte/tickets/${T4}`)
      await page.getByRole('button', { name: 'Tomar ticket' }).click()
      await expect(page.getByRole('button', { name: 'A favor del negocio' })).toBeDisabled()
      await foto('8-reclamo')
      await page.getByRole('button', { name: 'A favor del cliente' }).click()
      await page.getByLabel('Por qué se decide así').fill('El negocio no mandó ninguna prueba de la entrega.')
      await foto('9-decidir')
      await page.getByRole('dialog').getByRole('button', { name: 'Proponer a favor del cliente' }).click()
      await expect(page.getByText('El negocio no mandó ninguna prueba de la entrega.')).toBeVisible()
      await foto('10-propuesto')

      await navegarSinRecargar(page, `/soporte/tickets/${T1}`)
      await page.getByRole('button', { name: 'Usar una respuesta guardada' }).click()
      await page.getByRole('radio', { name: /Pago por QR/ }).check()
      await foto('11-elegir-respuesta')
      await page.getByRole('button', { name: 'Ponerla en el borrador' }).click()
      await expect(page.getByLabel('Tu respuesta a la persona')).toHaveValue(/hasta un día hábil/)
      Object.assign(e.tickets.find((t) => t.ticketId === T4)!, { estado: 'CERRADO', encuesta: { puntaje: 4, comentario: 'Me contestaron rápido y me explicaron bien.', creadaEn: new Date().toISOString() } })
      await navegarSinRecargar(page, `/soporte/tickets/${T4}`)
      await expect(page.getByText('4 de 5')).toBeVisible()
      await foto('12-encuesta')
      await navegarSinRecargar(page, '/soporte/respuestas')
      await expect(page.getByText('2 respuestas')).toBeVisible()
      await foto('13-respuestas')
      await page.getByRole('button', { name: /^Ver cambios/ }).first().click()
      await expect(page.getByText('La creó Ana')).toBeVisible()
      await foto('16-cambios')
      await page.keyboard.press('Escape')
      await page.getByRole('button', { name: 'Nueva respuesta' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Guardar' }).click()
      await expect(page.getByText('Escribí un título de 3 a 80 letras.')).toBeVisible()
      await foto('14-nueva-respuesta')
      await page.getByRole('dialog').getByLabel('Título').fill('Retiro en camino')
      await page.getByRole('dialog').getByLabel('Texto para la persona').fill('Tu retiro ya salió. El banco lo acredita en el día.')
      await page.getByRole('dialog').getByRole('button', { name: 'Guardar' }).click()
      await expect(page.getByText('3 respuestas')).toBeVisible()
      e.respuestas = []
      await navegarSinRecargar(page, '/soporte/tickets')
      await navegarSinRecargar(page, '/soporte/respuestas')
      await expect(page.getByText('Todavía no hay respuestas guardadas.')).toBeVisible()
      await foto('15-respuestas-vacia')
      expect(errores).toEqual([])
    })
  }
}
