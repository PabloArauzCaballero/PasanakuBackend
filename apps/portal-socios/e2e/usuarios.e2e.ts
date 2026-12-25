import { expect, test } from '@playwright/test'
import { esperarVista, prepararPortal } from './apoyo/doble'

test.describe('usuarios del negocio · backend simulado', () => {
  test('usuarios en tableta: la columna de acciones no tapa si la persona tiene acceso', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.setViewportSize({ width: 768, height: 1024 })
    await page.goto('/usuarios')
    await esperarVista(page, 'Usuarios')
    for (const persona of ['Persona Sintética A', 'Persona Sintética B']) {
      const fila = page.getByRole('row').filter({ hasText: persona })
      const chip = (await fila.getByText('Con acceso', { exact: true }).boundingBox())!
      const accion = (await fila.getByRole('button', { name: /^Cambiar acceso/ }).boundingBox())!
      expect(chip.x + chip.width, `el chip de ${persona} queda debajo de las acciones`).toBeLessThanOrEqual(accion.x)
    }
    vigia.verificar()
  })
})
