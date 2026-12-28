import { expect, test } from '@playwright/test'

/** CU-186 · la página pública de enlaces: texto como texto y botones por posición. La respuesta es un doble declarado. */
test('página pública de enlaces', async ({ page }) => {
  const errores: string[] = []
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route('**/paginas-de-enlaces/publicas/Kx7mPq2RtZ', (r) =>
    r.fulfill({
      status: 200,
      contentType: 'application/json',
      headers: { 'access-control-allow-origin': '*' },
      body: JSON.stringify({
        bloques: [
          { id: 'b0', posicion: 0, tipo: 'TITULO', texto: 'AportaYa en la feria de emprendedores' },
          { id: 'b1', posicion: 1, tipo: 'TEXTO', texto: '<script>alert(1)</script> se ve como texto.' },
          { id: 'b2', posicion: 2, tipo: 'ENLACE', texto: 'Cómo funciona' },
        ],
      }),
    }),
  )
  await page.goto('/p/Kx7mPq2RtZ')
  await expect(page.locator('#contenido').getByRole('link', { name: 'Cómo funciona' })).toBeVisible()
  await expect(page.getByText('<script>alert(1)</script>')).toBeVisible()
  const carpeta = process.env['CAPTURAS_DIR']
  if (carpeta) {
    for (const [ancho, width, height] of [['movil', 360, 800], ['tablet', 768, 1024], ['escritorio', 1280, 900]] as const)
      for (const tema of ['light', 'dark'] as const) {
        await page.setViewportSize({ width, height })
        await page.emulateMedia({ colorScheme: tema })
        await page.screenshot({ path: `${carpeta}/cu186-publica-${ancho}-${tema}.png`, fullPage: true })
      }
  }
  expect(errores).toEqual([])
})
