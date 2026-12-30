import { createHash } from 'node:crypto'
import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-45 · prueba visual de la bandeja de oficios y de la segunda firma. Servidor simulado y datos sintéticos, declarados. */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const enHoras = (h: number) => new Date(Date.now() + h * 3_600_000).toISOString()
const oficio = (n: number, extra: Record<string, unknown>) => ({ requerimientoId: `0b10c0e0-0000-4000-8000-00000000e00${n}`, autoridad: 'FISCALIA', numeroOficio: `OF-SINT-${n}`, fechaRecepcion: enHoras(-72), plazoRespuesta: enHoras(240), estado: 'RECIBIDO', conBloqueoDeSaldo: false, ...extra })
const OFICIOS = [
  oficio(1, { plazoRespuesta: enHoras(50) }),
  oficio(2, { estado: 'EN_PROCESO', preparadaPor: '0b10c0e0-0000-4000-8000-000000000999', plazoRespuesta: enHoras(10), conBloqueoDeSaldo: true }),
  oficio(3, { plazoRespuesta: enHoras(-5) }),
  oficio(4, { estado: 'RESPONDIDO' }),
]
const ARCHIVO = { name: 'respuesta-sintetica.pdf', mimeType: 'application/pdf', buffer: Buffer.from('respuesta sintética') }
const HUELLA = createHash('sha256').update(ARCHIVO.buffer).digest('hex')
const PREPARADA = { hashRespuesta: HUELLA, requerimientoId: OFICIOS[1]!.requerimientoId, autoridad: 'FISCALIA', numeroOficio: 'OF-SINT-2', plazoRespuesta: OFICIOS[1]!.plazoRespuesta, alcance: 'Movimientos sintéticos de enero a junio de 2026.', documentoUrl: 'https://oficios.example/of-2.pdf', respuestaUrl: 'https://oficios.example/r/of-2.pdf', preparadaPor: '0b10c0e0-0000-4000-8000-000000000999', preparadaEn: enHoras(-3), laPreparoQuienConsulta: false }

const json = (page: Page, patron: RegExp, cuerpo: unknown) => page.route(patron, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

for (const viewport of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`requerimientos y segunda firma — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      await page.emulateMedia({ colorScheme: tema })
      await json(page, /\/uif\/requerimientos(\?|$)/, { items: OFICIOS })
      await json(page, /\/uif\/requerimientos\/[^/]+\/respuesta$/, PREPARADA)
      await iniciarSesionDePrueba(page, ['CUMPLIMIENTO_REPORTAR', 'REQUERIMIENTO_AUTORIDAD_VER', 'REQUERIMIENTO_AUTORIDAD_GESTIONAR', 'REQUERIMIENTO_AUTORIDAD_APROBAR', 'AUDITORIA_LEER'])
      await navegarSinRecargar(page, '/cumplimiento/uif/requerimientos')
      const captura = (nombre: string) => page.screenshot({ path: `../../.playwright/backoffice/visual/requerimientos/${nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled' })

      await expect(page.getByText('Vencido', { exact: true }).filter({ visible: true }).first()).toBeVisible()
      await captura('bandeja')
      const aprobar = page.getByRole('button', { name: 'Revisar y aprobar la respuesta al oficio OF-SINT-2' })
      if (!(await aprobar.isVisible())) await page.getByRole('button', { name: /oficio OF-SINT-2/ }).first().click()
      await aprobar.click()
      await expect(page.getByRole('dialog').getByText(PREPARADA.alcance)).toBeVisible()
      const confirmar = page.getByRole('dialog').getByRole('button', { name: 'Aprobar y entregar' })
      await expect(confirmar).toBeDisabled()
      const archivo = page.getByRole('dialog').locator('input[type=file]')
      await archivo.setInputFiles({ ...ARCHIVO, buffer: Buffer.from('otro contenido') })
      await expect(page.getByRole('dialog').getByRole('alert')).toContainText('Este no es el archivo que se preparó')
      await captura('otro-archivo')
      await archivo.setInputFiles(ARCHIVO)
      await expect(confirmar).toBeEnabled()
      await captura('aprobar')
      await page.keyboard.press('Escape')
      const preparar = page.getByRole('button', { name: /respuesta al oficio OF-SINT-1/ })
      if (!(await preparar.isVisible())) await page.getByRole('button', { name: /oficio OF-SINT-1/ }).first().click()
      await preparar.click()
      await page.getByRole('dialog').locator('input[type=file]').setInputFiles(ARCHIVO)
      await expect(page.getByRole('dialog').getByRole('status')).toContainText(HUELLA)
      await captura('preparar')
      expect(errores).toEqual([])
    })
  }
}
