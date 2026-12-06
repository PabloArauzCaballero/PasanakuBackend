import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { SOCIO, estadoInicial, instalarDoble, vigilarRed } from './doble-del-alta'

/**
 * MKT Ola 2 · L3.H3.M4 — Prueba visual del alta del socio: bandeja, ficha, importación con errores de celda y la
 * bandeja en error, en 3 viewports (360×800, 768×1024, 1280×800) × 2 temas, con movimiento reducido. **Backend
 * simulado** (`doble-del-alta.ts`). Capturas en `.playwright/backoffice/visual/socios/` (gitignored; artifact de CI).
 * Cada captura exige consola sin errores y que la página no se desborde a lo ancho.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 800 },
  { nombre: 'tablet', width: 768, height: 1024 },
  { nombre: 'escritorio', width: 1280, height: 800 },
] as const
const TEMAS = ['light', 'dark'] as const
const DIR = '../../.playwright/backoffice/visual/socios'
const CSV = { name: 'catalogo.csv', mimeType: 'text/csv', buffer: Buffer.from('titulo,precio\nPan integral,12.50') }

async function preparar(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  return errores
}

async function foto(page: Page, nombre: string, v: (typeof VIEWPORTS)[number], tema: string): Promise<void> {
  const ancho = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  expect(ancho, 'la página no se desborda a lo ancho').toBeLessThanOrEqual(0)
  await page.screenshot({ path: `${DIR}/${nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
}

for (const v of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`socios visual — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      const estado = estadoInicial()
      estado.documentos.push({ documentoId: '00000000-0000-4000-8000-000000000001', tipo: 'NIT', tipoContenido: 'application/pdf', tamanoBytes: 184_320, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-02T12:00:00Z' })
      estado.cuenta = { instrumentoId: 'i', entidadFinanciera: 'Banco Sintético', enmascarado: '****4321', titularNombre: 'Panadería Sintética SRL', moneda: 'BOB', estadoVerificacion: 'PENDIENTE', bloqueadoHasta: '2026-12-08T12:00:00Z' }
      await instalarDoble(page, {}, estado)
      await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])

      await navegarSinRecargar(page, '/publicidad/socios')
      await expect(page.getByText('Ferretería Ficticia SA').first()).toBeVisible()
      await foto(page, 'bandeja', v, tema)

      await navegarSinRecargar(page, `/publicidad/socios/${SOCIO}`)
      await expect(page.getByRole('heading', { level: 1, name: 'Panadería Sintética SRL' })).toBeVisible()
      await expect(page.getByText('Pendiente de verificación')).toBeVisible()
      await foto(page, 'ficha', v, tema)

      await navegarSinRecargar(page, `/publicidad/socios/${SOCIO}/importacion`)
      await page.getByLabel(/Planilla/).setInputFiles(CSV)
      await page.getByRole('button', { name: 'Revisar planilla' }).click()
      await expect(page.getByText('Error: El precio va con punto y dos decimales')).toBeVisible()
      await foto(page, 'importacion', v, tema)
      expect(errores).toEqual([])
      // R0 #639 H12: el camino visual no admite ninguna respuesta 4xx/5xx (el error de celda llega en un 200).
      expect(red, `respuestas 4xx/5xx: ${red.join(' | ')}`).toEqual([])
    })

    test(`socios visual error — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await preparar(page, v, tema)
      const red = vigilarRed(page)
      await instalarDoble(page, { bandeja: 500 })
      await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])
      await navegarSinRecargar(page, '/publicidad/socios')
      await expect(page.getByRole('button', { name: /intentar/i })).toBeVisible()
      await foto(page, 'bandeja-error', v, tema)
      expect(errores).toEqual([])
      expect(red.length, `solo el 500 provocado: ${red.join(' | ')}`).toBeGreaterThan(0)
      expect(red.every((r) => r.startsWith('500 GET /api/v1/socios'))).toBe(true)
    })
  }
}
