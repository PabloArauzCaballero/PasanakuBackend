import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-143, flujos 6a.5 a 6a.9 · quién del equipo podría ser dueño de un negocio: **UI contra DOBLE** (`page.route`, datos
 * SINTÉTICOS) del contrato de publicidad. Capturas en `.playwright/backoffice/visual/vinculos/` (gitignored; artifact de CI).
 */
const ID = 'c5000000-0000-4000-8000-000000000001'
const DIR = '../../.playwright/backoffice/visual/vinculos'
const caso = { vinculoId: ID, socioId: ID, razonSocial: 'Panadería Sintética SRL', persona: 'María Elena Dueña Sintética', dueno: 'Dueña Sintética María', documentoEnmascarado: '***567', parecido: 'IGUAL', estado: 'ABIERTO', esSobreMi: false, yaDecidio: true, desde: '2026-12-01T12:00:00Z' }
const mio = { ...caso, vinculoId: ID.replace(/1$/, '2'), persona: 'Oficial Sintético', dueno: 'Oficial Sintetico Prueba', parecido: 'PARECIDO', esSobreMi: true, yaDecidio: false }

async function preparar(page: Page): Promise<unknown[]> {
  const decisiones: unknown[] = []
  await page.route('**/api/v1/socios/posibles-vinculos*', (r) => r.fulfill({ json: { items: decisiones.length ? [mio] : [caso, mio], proximoCursor: null } }))
  await page.route('**/api/v1/socios/posibles-vinculos/*/resolucion', (r) => {
    decisiones.push(r.request().postDataJSON())
    return r.fulfill({ json: { ...caso, estado: 'OTRA_PERSONA' } })
  })
  await iniciarSesionDePrueba(page, ['SUPERVISOR_CUMPLIMIENTO', 'ver:cumplimiento'])
  return decisiones
}

test('el supervisor resuelve un caso, con el teclado y sin perder el foco', async ({ page }) => {
  const decisiones = await preparar(page)
  await navegarSinRecargar(page, '/cumplimiento/vinculos')
  await expect(page.getByText('Tu nombre es igual o parecido al del dueño')).toBeVisible()
  const resolver = page.getByRole('button', { name: /Resolver el caso de María/ })
  await resolver.press('Enter')
  await expect(page.getByRole('dialog', { name: '¿Es la misma persona?' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(resolver).toBeFocused()
  await resolver.press('Enter')
  await page.getByRole('button', { name: 'Guardar decisión' }).click()
  await expect(page.getByText('Elegí una opción.')).toBeVisible()
  await page.getByRole('radio', { name: /Es otra persona/ }).check()
  await page.getByLabel('Qué comparaste').fill('Cédula comparada hoy')
  await page.getByRole('button', { name: 'Guardar decisión' }).click()
  await expect(page.getByText('Guardado: es otra persona')).toBeVisible()
  expect(decisiones).toEqual([{ decision: 'OTRA_PERSONA', motivo: 'Cédula comparada hoy' }])
})

for (const [nombre, width, height] of [['movil', 360, 800], ['tablet', 768, 1024], ['escritorio', 1280, 800]] as const) {
  for (const tema of ['light', 'dark'] as const) {
    test(`vínculos visual — ${nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width, height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      await preparar(page)
      const foto = async (vista: string) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), `${vista}: sin desborde`).toBe(true)
        await page.screenshot({ path: `${DIR}/${vista}.${nombre}.${tema}.png`, animations: 'disabled' })
      }
      await navegarSinRecargar(page, '/cumplimiento/vinculos')
      await expect(page.getByText('Panadería Sintética SRL').first()).toBeVisible()
      await foto('bandeja')
      await page.getByRole('button', { name: /Resolver el caso de María/ }).click()
      await page.getByRole('button', { name: 'Guardar decisión' }).click()
      await expect(page.getByText('Elegí una opción.')).toBeVisible()
      await foto('resolver')
    })
  }
}
