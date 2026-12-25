import { type Page } from '@playwright/test'
import { esperarVista } from '../../e2e/apoyo/doble'

/** Va a una pantalla por el menú lateral (sin recargar: el token de acceso vive solo en memoria). */
export async function irA(page: Page, entrada: string, titulo: string): Promise<void> {
  await page.getByRole('navigation').first().getByRole('link', { name: entrada }).click()
  await esperarVista(page, titulo)
}
