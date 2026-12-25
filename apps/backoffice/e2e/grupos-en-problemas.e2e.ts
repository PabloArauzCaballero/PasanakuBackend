import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-66 y CU-67 · «Grupos en problemas», solo lectura: **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) de `garantia.yaml`.
 * Capturas en `.playwright/backoffice/visual/grupos-en-problemas/` (gitignored; artifact de CI).
 */
const GRUPO = 'b5000000-0000-4000-8000-000000000001'
const DIR = '../../.playwright/backoffice/visual/grupos-en-problemas'
const dinero = (monto: string) => ({ monto, moneda: 'BOB' })
const atraso = (p: object) => ({ expedienteId: GRUPO, codigo: 'EXP-0001', estado: 'NOTIFICADO', situacion: 'FIRME', diasDeAtraso: 36, monto: dinero('300.00'), frenaLaEntrega: true, ...p })
const LISTA = {
  pagina: 1, limite: 20, total: 2, accionesHabilitadas: false,
  items: [
    { grupoId: GRUPO, desde: '2026-11-01T12:00:00Z', atrasos: [atraso({ reemplazo: { reemplazoId: GRUPO, estado: 'PROPUESTO' } }), atraso({ expedienteId: 'e2', codigo: 'EXP-0002', situacion: 'EN_PLAZO_DE_DESCARGO', diasDeAtraso: 4, frenaLaEntrega: false, limiteDeDescargo: '2026-12-28T12:00:00Z' })] },
    { grupoId: 'c6000000-0000-4000-8000-000000000002', desde: '2026-12-01T12:00:00Z', atrasos: [atraso({ expedienteId: 'e3', codigo: 'EXP-0003', situacion: 'EN_APELACION', diasDeAtraso: 1, frenaLaEntrega: false })] },
  ],
}
const persona = (id: string, aportado: string, recibido: string, aDevolver: string, aCobrarle: string) => ({ participanteId: id, aportado: dinero(aportado), recibido: dinero(recibido), aDevolver: dinero(aDevolver), aCobrarle: dinero(aCobrarle) })
const PREVIA = { masaARepartir: dinero('200.00'), totalADevolver: dinero('1400.00'), totalACobrar: dinero('1200.00'), diferencia: dinero('0.00'), alcanza: true, alcanzaConLoQueHay: false, liquidaciones: [persona('1', '700.00', '1900.00', '0.00', '1200.00'), persona('2', '700.00', '0.00', '700.00', '0.00'), persona('3', '700.00', '0.00', '700.00', '0.00')] }

async function preparar(page: Page): Promise<string[]> {
  const escrituras: string[] = []
  page.on('request', (r) => { if (r.method() !== 'GET' && r.url().includes('/garantia/')) escrituras.push(r.url()) })
  await page.route('**/api/v1/garantia/grupos-trabados*', (r) => r.fulfill({ json: LISTA }))
  await page.route('**/api/v1/garantia/grupos/*/disolucion/vista-previa', (r) => r.fulfill({ json: PREVIA }))
  await page.route('**/api/v1/grupos/backoffice*', (r) => r.fulfill({ json: [{ grupoId: GRUPO, codigo: 'GRP-7', nombre: 'Vecinos Sintéticos', estado: 'EN_CURSO', montoAporte: '100.00', moneda: 'BOB', periodicidad: 'MENSUAL', cuposTotales: 10, cuposOcupados: 10 }] }))
  await iniciarSesionDePrueba(page, ['ver:operacion', 'PARTICIPANTES_LEER', 'BILLETERA_VER_TERCEROS', 'AUDITORIA_LEER', 'INCUMPLIMIENTO_RESOLVER'])
  return escrituras
}

for (const [nombre, width, height] of [['movil', 360, 800], ['tablet', 768, 1024], ['escritorio', 1280, 800]] as const) {
  for (const tema of ['light', 'dark'] as const) {
    test(`grupos en problemas — ${nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width, height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      const escrituras = await preparar(page)
      await navegarSinRecargar(page, '/operacion/grupos-en-problemas')
      await expect(page.getByRole('heading', { name: 'Vecinos Sintéticos · GRP-7' })).toBeVisible()
      await expect(page.getByText('Por ahora solo se puede mirar')).toBeVisible()
      await expect(page.getByRole('button', { name: /reemplazar|disolver|ejecutar|aprobar/i })).toHaveCount(0)
      await page.getByRole('button', { name: 'Ver cuánto recibiría cada uno' }).first().click()
      await expect(page.getByText('Integrante 3')).toBeVisible()
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), 'sin desborde').toBe(true)
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${DIR}/lista.${nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      await page.getByRole('button', { name: 'Ocultar la vista previa' }).click()
      await page.route('**/api/v1/garantia/grupos/*/disolucion/vista-previa', (r) => r.fulfill({ json: { ...PREVIA, masaARepartir: dinero('170.00'), diferencia: dinero('-30.00'), alcanza: false } }))
      await page.getByRole('button', { name: 'Ver cuánto recibiría cada uno' }).first().click()
      await expect(page.getByText('Hay menos plata')).toBeVisible()
      await page.evaluate(() => window.scrollTo(0, 0))
      await page.screenshot({ path: `${DIR}/no-cuadra.${nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      expect(escrituras, 'solo lee').toEqual([])
    })
  }
}
