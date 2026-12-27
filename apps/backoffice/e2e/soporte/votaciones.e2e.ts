import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'

/** CU-63 · buscar y detener una votación: 3 viewports × 2 temas, **backend simulado**. Capturas en `.playwright/` (gitignored). */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 800 },
  { nombre: 'tablet', width: 768, height: 1024 },
  { nombre: 'escritorio', width: 1280, height: 800 },
] as const
const DIR = '../../.playwright/backoffice/visual/votaciones'
const MOTIVO = 'El grupo avisó que votaron con una cuenta ajena.'
const base = { grupoId: '00000000-0000-4000-8000-0000000000d1', grupoCodigo: 'GRP-0007', grupoNombre: 'Las vecinas del barrio San Roque', propuestoPor: '00000000-0000-4000-8000-0000000000e1', abiertaEn: '2026-12-26T13:00:00Z', cierraEn: '2026-12-29T13:00:00Z' }

for (const v of VIEWPORTS) {
  for (const tema of ['light', 'dark'] as const) {
    test(`votaciones — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores: string[] = []
      page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text()) })
      const foto = async (nombre: string) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), `${nombre}: sin desborde`).toBeLessThanOrEqual(0)
        await page.screenshot({ path: `${DIR}/${nombre}.${v.nombre}.${tema}.png`, animations: 'disabled' })
      }
      await page.setViewportSize({ width: v.width, height: v.height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      let freno: Record<string, string> | undefined
      let caida = false
      const envios: unknown[] = []
      await page.route('**/api/v1/acuerdos/**', async (ruta) => {
        const pedido = ruta.request()
        if (pedido.method() === 'POST') {
          envios.push(pedido.postDataJSON())
          freno = { motivo: MOTIVO, frenadoPor: base.propuestoPor, frenadoEn: '2026-12-27T13:00:00Z' }
          return ruta.fulfill({ json: freno })
        }
        if (caida) return ruta.fulfill({ status: 500, json: { codigo: 'AP-SISTEMA-01', mensaje: 'x', trazaId: 'traza-de-prueba' } })
        const todas = new URL(pedido.url()).searchParams.get('soloAbiertas') === 'false'
        const filas = [
          { ...base, acuerdoId: '00000000-0000-4000-8000-0000000000c1', tipo: 'DISOLUCION', estado: freno ? 'CANCELADO' : 'ABIERTO', descripcion: 'Terminar el grupo en marzo porque varias personas se mudan.', votos: 2, ...(freno ? { freno } : {}) },
          { ...base, acuerdoId: '00000000-0000-4000-8000-0000000000c2', tipo: 'TRASPASO_CUPO', estado: 'APROBADO', descripcion: 'Pasar el cupo 4 a otra persona del grupo.', votos: 7 },
        ]
        return ruta.fulfill({ json: filas.filter((f) => todas || f.estado === 'ABIERTO') })
      })
      await iniciarSesionDePrueba(page, ['VOTACION_FRENAR'], 'RESPONSABLE_RIESGOS')
      await navegarSinRecargar(page, '/soporte/votaciones')
      await expect(page.getByText('Buscá un grupo para ver sus votaciones.')).toBeVisible()
      await foto('1-inicio')
      await page.getByRole('searchbox').fill('vecinas')
      await page.getByRole('button', { name: 'Buscar', exact: true }).click()
      await expect(page.getByText('Votaron 2 personas')).toBeVisible()
      expect(page.url()).not.toContain('vecinas')
      await foto('2-lista')
      await page.getByRole('button', { name: /^Detener votación de/ }).click()
      const dialogo = page.getByRole('dialog')
      await dialogo.getByLabel('Motivo').fill(MOTIVO)
      await foto('3-dialogo')
      await dialogo.getByRole('button', { name: 'Detener votación' }).click()
      await expect(page.getByText('La votación quedó detenida.')).toBeVisible()
      expect(envios).toEqual([{ motivo: MOTIVO }])
      await foto('4-hecho-y-vacia')
      await page.getByText('Incluir las que ya terminaron', { exact: true }).click()
      await expect(page.getByText(MOTIVO)).toBeVisible()
      await foto('5-con-terminadas')
      caida = true
      await page.getByRole('button', { name: 'Buscar', exact: true }).click()
      await expect(page.getByRole('button', { name: 'Volver a intentar' })).toBeVisible()
      await foto('6-error')
      expect(errores).toEqual([])
    })
  }
}
