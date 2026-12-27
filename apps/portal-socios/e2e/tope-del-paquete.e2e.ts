import { expect, test } from '@playwright/test'
import path from 'node:path'
import { error } from '../pruebas/doble/comunes'
import { productoCreado, TITULO_SIN_ESPACIOS } from '../pruebas/doble/publicidad'
import { esperarAnimaciones, esperarVista, json, prepararPortal } from './apoyo/doble'

/** CU-147 con CU-175 · «backend simulado»: el tope del paquete queda a la vista y un título sin espacios no ensancha la página. */
const DIR = process.env['CAPTURAS_DIR'] ?? path.resolve(__dirname, '../../../.playwright/portal-socios-capturas')
const ANCHOS = { movil: { width: 360, height: 800 }, tablet: { width: 768, height: 1024 }, escritorio: { width: 1280, height: 800 } }

for (const [nombre, tamano] of Object.entries(ANCHOS)) {
  for (const tema of ['light', 'dark'] as const) {
    test(`alta de un producto sin lugar y con título largo · ${nombre} · ${tema}`, async ({ page }) => {
      const vigia = await prepararPortal(page)
      vigia.esperar(409)
      let hayLugar = false
      await page.route(/\/socios\/[^/]+\/productos$/, (r) => {
        if (r.request().method() !== 'POST') return r.fallback()
        return hayLugar ? json(r, { ...productoCreado, titulo: TITULO_SIN_ESPACIOS }, 201) : json(r, { ...error('AP-CU175-05'), detalle: { tope: 'PRODUCTOS', maximo: 5, usados: 5 } }, 409)
      })
      await page.setViewportSize(tamano)
      await page.emulateMedia({ colorScheme: tema })
      await page.goto('/productos')
      await esperarVista(page, 'Productos')
      await page.getByRole('button', { name: 'Nuevo producto' }).click()
      const cajon = page.getByRole('dialog', { name: 'Nuevo producto' })
      await cajon.getByLabel('Título').fill(TITULO_SIN_ESPACIOS)
      await cajon.getByLabel('Precio').fill('10,00')
      await cajon.getByLabel('Categoría').selectOption({ index: 1 })
      await cajon.getByLabel('Entrega en días').fill('1')
      await cajon.getByRole('button', { name: 'Crear producto' }).click()
      const alerta = cajon.getByRole('alert').filter({ hasText: 'admite hasta 5 productos y ya tenés 5' })
      await expect(alerta).toBeFocused()
      await expect(alerta).toBeInViewport({ ratio: 1 })
      await esperarAnimaciones(page)
      await page.screenshot({ path: path.join(DIR, `productos-tope--${nombre}--${tema}.png`) })

      hayLugar = true
      await cajon.getByRole('button', { name: 'Crear producto' }).click()
      await expect(page.getByText(`Creamos «${TITULO_SIN_ESPACIOS}»`)).toBeVisible()
      await esperarAnimaciones(page)
      await page.screenshot({ path: path.join(DIR, `productos-titulo-largo--${nombre}--${tema}.png`) })
      expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(0)
      vigia.verificar()
    })
  }
}
