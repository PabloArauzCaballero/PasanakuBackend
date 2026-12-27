import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { SOCIO, estadoInicial, instalarDoble, vigilarRed } from './socios/doble-del-alta'

/**
 * CU-143 — Prueba visual de los negocios vistos por Cumplimiento: la lista, la ficha con el aviso de listas simuladas, el
 * motivo para abrir un documento reservado y la lista en error, en 3 anchos × 2 temas. **Backend simulado**
 * (`doble-del-alta.ts`). Capturas en `.playwright/backoffice/visual/negocios/` (fuera del repo).
 */
const VIEWPORTS = { movil: { width: 360, height: 800 }, tablet: { width: 768, height: 1024 }, escritorio: { width: 1280, height: 800 } } as const
const DIR = '../../.playwright/backoffice/visual/negocios'

for (const [ancho, tamano] of Object.entries(VIEWPORTS)) {
  for (const tema of ['light', 'dark'] as const) {
    test(`negocios de Cumplimiento — ${ancho} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => {
        if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
      })
      const foto = async (nombre: string): Promise<void> => {
        const sobra = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
        expect(sobra, `${nombre}: la página no se desborda a lo ancho`).toBeLessThanOrEqual(0)
        await page.screenshot({ path: `${DIR}/${nombre}.${ancho}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      await page.setViewportSize(tamano)
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      const red = vigilarRed(page)
      const fallas: { bandeja?: number } = {}
      const estado = estadoInicial()
      const nit = { documentoId: '00000000-0000-4000-8000-000000000001', tipo: 'NIT', tipoContenido: 'application/pdf', tamanoBytes: 184_320, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-02T12:00:00Z', reservado: false }
      estado.documentos.push(nit, { ...nit, documentoId: '00000000-0000-4000-8000-000000000002', tipo: 'PODER_REPRESENTANTE', reservado: true })
      const suelto = { ...nit, tipo: 'OTRO', reservado: true }
      estado.documentos.push({ ...suelto, documentoId: '00000000-0000-4000-8000-000000000003' }, { ...suelto, documentoId: '00000000-0000-4000-8000-000000000004', creadoEn: '2026-12-03T15:30:00Z' })
      estado.cribado = { cribadoId: 'c', resultado: 'SIN_COINCIDENCIA' }
      await instalarDoble(page, fallas, estado)
      await iniciarSesionDePrueba(page, ['CUMPLIMIENTO_CASOS', 'DOCUMENTO_IDENTIDAD_VER'])

      await navegarSinRecargar(page, '/cumplimiento/negocios')
      await expect(page.getByText('Panadería Sintética SRL').first()).toBeVisible()
      await foto('lista')

      await navegarSinRecargar(page, `/cumplimiento/negocios/${SOCIO}`)
      await expect(page.getByText('Listas simuladas: no sirve como control real')).toBeVisible()
      await expect(page.getByRole('button', { name: /^Descargar/ })).toHaveCount(0)
      await expect(page.getByRole('button', { name: /^Abrir Otro.* del / })).toHaveCount(2)
      await foto('ficha')

      await page.getByRole('button', { name: 'Abrir Poder del representante' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Abrir documento' }).click()
      await expect(page.getByRole('dialog').getByText(/al menos 10 letras/)).toBeVisible()
      await foto('motivo-sin-escribir')
      await page.getByRole('dialog').getByRole('button', { name: 'Volver' }).click()
      expect(red, `respuestas 4xx/5xx: ${red.join(' | ')}`).toEqual([])

      fallas.bandeja = 500
      await navegarSinRecargar(page, '/cumplimiento/negocios')
      await expect(page.getByRole('button', { name: /intentar/i })).toBeVisible()
      await foto('lista-error')
      expect(errores).toEqual([])
    })
  }
}
