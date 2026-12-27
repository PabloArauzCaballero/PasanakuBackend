import { expect, test, type Page } from '@playwright/test'
import { violacionesGraves } from '../apoyo/accesibilidad'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'

/**
 * CU-52 · R-CON-09 · la devolución rechazada en la bandeja de reclamos. **BACKEND SIMULADO, DECLARADO** (regla 80.3.10): datos
 * sintéticos con la forma del contrato. El servicio real lo prueban CU52AtenderTareasTest y TareasDeReclamoWebTest.
 */
const ID = (n: number) => `00000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const CAPTURAS = process.env['CAPTURAS_DIR']
const base = { devolucionId: ID(40), retirada: false, rechazadaEn: '2026-12-21T15:00:00Z', estado: 'PENDIENTE', laRechazaste: false, laTenes: false }
const TAREAS = [
  { ...base, tareaId: ID(1), reclamoId: ID(11), codigo: 'RC-SINTETICO-1', origen: 'COMISION', motivo: 'RECLAMO_PROCEDENTE', urgente: true, venceEn: '2026-12-23T23:00:00Z' },
  { ...base, tareaId: ID(2), reclamoId: ID(12), codigo: 'RC-SINTETICO-2', origen: 'REEMBOLSO', motivo: 'DUPLICADO', urgente: false, venceEn: '2099-01-12T23:00:00Z' },
]

async function doble(page: Page): Promise<string[]> {
  const escritos: string[] = []
  await page.route(/\/api\/v1\/reclamos(\/|\?|$)/, async (route) => {
    const url = new URL(route.request().url())
    const ruta = url.pathname.replace(/^.*\/api\/v1/, '')
    const json = (cuerpo: object) => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
    if (ruta.endsWith('/toma')) {
      escritos.push(ruta)
      return json({ ...TAREAS[0], estado: 'TOMADA', laTenes: true })
    }
    if (ruta.endsWith('/resolucion')) {
      escritos.push(`${ruta} ${route.request().postData()}`)
      return json({ ...TAREAS[0], estado: 'RESUELTA' })
    }
    return ruta === '/reclamos/tareas' ? json({ items: TAREAS, hayMas: false }) : json({ items: [], proximoLimite: null, proximoId: null })
  })
  return escritos
}

test('la tarea urgente va primero, dicha con palabras, y se toma y se cierra con teclado', async ({ page }) => {
  const escritos = await doble(page)
  await iniciarSesionDePrueba(page, ['RECLAMO_VER', 'RECLAMO_ATENDER'], 'SOPORTE')
  await navegarSinRecargar(page, '/operacion/reclamos')
  const tarjetas = page.locator('ap-tarjeta-de-tarea')
  await expect(tarjetas).toHaveCount(2)
  await expect(tarjetas.first()).toContainText('Urgente: a la persona ya se le contestó')
  await expect(tarjetas.first()).toContainText('Vencida')
  if (CAPTURAS) {
    for (const [nombre, width, height] of [['movil', 390, 844], ['tablet', 820, 1180], ['escritorio', 1440, 900]] as const) {
      await page.setViewportSize({ width, height })
      for (const tema of ['light', 'dark'] as const) {
        await page.emulateMedia({ colorScheme: tema })
        await page.screenshot({ path: `${CAPTURAS}/tareas-${nombre}-${tema}.png`, fullPage: true })
      }
    }
    await page.emulateMedia({ colorScheme: 'light' })
  }
  expect(await violacionesGraves(page)).toEqual([])
  const tomar = tarjetas.first().getByRole('button', { name: 'Tomar' })
  await tomar.focus()
  await page.keyboard.press('Enter')
  const cerrar = tarjetas.first().getByRole('button', { name: 'Cerrar con una decisión' })
  await cerrar.click()
  const dialogo = page.getByRole('dialog')
  await dialogo.getByRole('radio', { name: 'No corresponde devolver' }).check()
  await dialogo.getByRole('textbox', { name: 'Nota' }).fill('Se revisó con la persona y no corresponde devolver.')
  if (CAPTURAS) await page.screenshot({ path: `${CAPTURAS}/tareas-cerrar.png` })
  await dialogo.getByRole('button', { name: 'Cerrar la tarea' }).click()
  await expect(page.getByText('Quedó cerrada la tarea del reclamo RC-SINTETICO-1.')).toBeVisible()
  await expect(tarjetas).toHaveCount(1)
  expect(escritos).toHaveLength(2)
})
