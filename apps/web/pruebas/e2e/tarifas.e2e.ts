import { expect, test } from '@playwright/test'
import path from 'node:path'

/**
 * Condición 145 · `/tarifas` dice dónde se ve el costo y no lo inventa: al abrir no muestra importes ni pide nada al tarifario;
 * el costo aparece solo cuando la persona lo pregunta (`simulador-de-costos.e2e.ts`). Las capturas (3 tamaños × 2 temas) se guardan solo si se indica `CAPTURAS_DIR`.
 */
const VIEWPORTS = { movil: { width: 360, height: 740 }, tablet: { width: 768, height: 1024 }, escritorio: { width: 1280, height: 900 } }

test('tarifas: explica dónde se ve el costo; al abrir, sin importes ni pedidos al tarifario', async ({ page }) => {
  const problemas: string[] = []
  page.on('console', (m) => m.type() === 'error' && problemas.push(m.text()))
  page.on('pageerror', (e) => problemas.push(e.message))
  page.on('request', (r) => r.url().includes('/comisiones/') && problemas.push(r.url()))

  await page.goto('/tarifas')
  const contenido = page.getByRole('main')
  await expect(contenido).toContainText('antes de que confirmes')
  await expect(contenido).toContainText('cada descuento en su propia línea')
  await expect(contenido).not.toContainText(/Bs\s*\d|\d\s*%|gratis|no tiene comisión/i)

  for (const [vp, tamano] of Object.entries(VIEWPORTS)) {
    for (const tema of ['light', 'dark']) {
      await page.setViewportSize(tamano)
      await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), tema)
      const desborde = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      expect(desborde, `${vp} ${tema}: sin desplazamiento horizontal`).toBeLessThanOrEqual(0)
      const carpeta = process.env['CAPTURAS_DIR']
      if (carpeta) await page.screenshot({ path: path.join(carpeta, `tarifas-${vp}-${tema}.png`), fullPage: true })
    }
  }
  expect(problemas).toEqual([])
})
