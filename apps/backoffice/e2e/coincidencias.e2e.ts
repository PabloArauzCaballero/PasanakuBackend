import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-143 paso 6a · el oficial resuelve una coincidencia: **UI contra DOBLE** (`page.route`, datos SINTÉTICOS) de los contratos
 * de publicidad y cumplimiento. El recorrido con servicios reales está en `docs/trabajo/2026-12-25-e7-kyp-proveedores/recorrido`.
 * Capturas en `.playwright/backoffice/visual/coincidencias/` (gitignored; artifact de CI).
 */
const ID = 'c4000000-0000-4000-8000-000000000001'
const SOCIO = '6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41'
const DIR = '../../.playwright/backoffice/visual/coincidencias'
const CONFIRMADA_EN = '2026-12-02T15:00:00Z'
const CRUZADO = { ordenId: '00000000-0000-4000-8000-000000000009', estado: 'PAGADA', neto: { monto: '150.00', moneda: 'BOB' }, pedidoEn: '2026-12-02T14:59:00Z', enviadoEn: '2026-12-02T15:00:01Z', pagadoEn: '2026-12-02T15:04:00Z' }
const coincidencia = { cribadoId: ID, socioId: SOCIO, razonSocial: 'Panadería Sintética SRL', sobre: 'BENEFICIARIO', nombre: 'Dueña Sintética', documentoEnmascarado: '***567', estado: 'POR_RESOLVER', intervine: false, listasSimuladas: true, desde: '2026-12-01T12:00:00Z' }
const expediente = {
  socioId: SOCIO, razonSocial: 'Panadería Sintética SRL', nit: '1234567', estadoSocio: 'POSTULADO', estado: 'OBSERVADO', faltantes: ['CRIBADO_BENEFICIARIOS'], creadoEn: '2026-12-01T12:00:00Z',
  documentos: [{ documentoId: '00000000-0000-4000-8000-000000000001', tipo: 'NIT', tipoContenido: 'application/pdf', tamanoBytes: 184_320, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-02T12:00:00Z', reservado: false }, { documentoId: '00000000-0000-4000-8000-000000000002', tipo: 'PODER_REPRESENTANTE', tipoContenido: 'application/pdf', tamanoBytes: 204_800, huellaSha256: 'b'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-02T12:00:00Z', reservado: true }],
  representanteLegal: { usuarioId: 'u', nombre: 'Ana P.', kycAprobado: true },
  beneficiarios: [{ beneficiarioId: 'b-1', nombre: 'Dueña Sintética', documentoEnmascarado: '***567', criterio: 'PARTICIPACION', porcentaje: '60.00', expuestoPoliticamente: false, resultadoCribado: 'COINCIDENCIA_POTENCIAL' }],
}

async function preparar(page: Page): Promise<unknown[]> {
  const decisiones: unknown[] = []
  await page.route('**/api/v1/socios/coincidencias*', (r) => r.fulfill({ json: { items: [coincidencia, { ...coincidencia, cribadoId: ID.replace(/1$/, '2'), sobre: 'NEGOCIO', nombre: 'Panadería Sintética SRL', estado: 'ESPERA_DATOS' }], proximoCursor: null } }))
  await page.route(`**/api/v1/socios/coincidencias/${ID}`, (r) => r.fulfill({ json: coincidencia }))
  await page.route(`**/api/v1/socios/expedientes/${SOCIO}`, (r) => r.fulfill({ json: expediente }))
  await page.route('**/api/v1/cribados/**', (r) => {
    if (r.request().method() === 'GET') return r.fulfill({ json: { cribadoId: ID, resueltoEn: CONFIRMADA_EN } })
    decisiones.push(r.request().postDataJSON())
    return r.fulfill({ json: { cribadoId: ID } })
  })
  await page.route(`**/api/v1/billeteras-de-socio/${SOCIO}/retiros/enviados*`, (r) => r.fulfill({ json: { items: [CRUZADO], proximoCursor: null } }))
  await iniciarSesionDePrueba(page, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER', 'ver:cumplimiento'])
  return decisiones
}

test('el oficial descarta una coincidencia: motivo, evidencia y confirmación', async ({ page }) => {
  const decisiones = await preparar(page)
  await navegarSinRecargar(page, '/cumplimiento/coincidencias')
  await page.getByRole('button', { name: /coincidencia de Dueña Sintética/ }).click()
  await page.getByRole('button', { name: 'Guardar decisión' }).click()
  await expect(page.getByText('Elegí una opción.')).toBeVisible()
  await page.getByRole('radio', { name: /No es/ }).check()
  await page.getByLabel('Motivo').fill('Homónimo: otra fecha de nacimiento')
  await page.getByLabel('Qué revisaste').fill('Cédula revisada hoy')
  await page.getByRole('button', { name: 'Descartar coincidencia' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Descartar coincidencia' }).click()
  await expect(page.getByText('Coincidencia descartada')).toBeVisible()
  expect(decisiones).toEqual([{ decision: 'DESCARTADA', fundamento: 'Homónimo: otra fecha de nacimiento', evidencia: 'Cédula revisada hoy' }])
})

for (const [nombre, width, height] of [['movil', 360, 800], ['tablet', 768, 1024], ['escritorio', 1280, 800]] as const) {
  for (const tema of ['light', 'dark'] as const) {
    test(`coincidencias visual — ${nombre} × ${tema}`, async ({ page }) => {
      await page.setViewportSize({ width, height })
      await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
      await preparar(page)
      const foto = async (vista: string) => {
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth), `${vista}: sin desborde`).toBe(true)
        await page.screenshot({ path: `${DIR}/${vista}.${nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      }
      await navegarSinRecargar(page, '/cumplimiento/coincidencias')
      await expect(page.getByText('Dueña Sintética').first()).toBeVisible()
      await foto('bandeja')
      await navegarSinRecargar(page, `/cumplimiento/coincidencias/${ID}`)
      await page.getByRole('radio', { name: /pedir más datos/ }).check()
      await page.getByRole('button', { name: 'Pedir datos' }).click()
      await expect(page.getByText('Elegí al menos un dato.')).toBeVisible()
      await page.evaluate(() => window.scrollTo(0, 0))
      await foto('decidir')
      await page.getByRole('button', { name: 'Abrir Poder del representante' }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Abrir documento' }).click()
      await expect(page.getByText('Escribí para qué lo abrís')).toBeVisible()
      await foto('abrir-reservado')
      await page.getByRole('dialog').getByRole('button', { name: 'Volver' }).click()
      await page.route(`**/api/v1/socios/coincidencias/${ID}`, (r) => r.fulfill({ json: { ...coincidencia, estado: 'CONFIRMADA' } }))
      await navegarSinRecargar(page, '/cumplimiento/coincidencias')
      await navegarSinRecargar(page, `/cumplimiento/coincidencias/${ID}`)
      await expect(page.getByRole('heading', { name: 'Liberar al negocio' })).toBeVisible()
      await page.evaluate(() => window.scrollTo(0, 0))
      await expect(page.getByRole('heading', { name: 'Retiros después de la confirmación' })).toBeVisible()
      await expect(page.getByText('Pagado', { exact: true })).toBeVisible()
      await foto('liberar')
      await page.route(`**/api/v1/socios/coincidencias/${ID}`, (r) => r.fulfill({ json: { ...coincidencia, sobre: 'NEGOCIO', nombre: coincidencia.razonSocial, listasSimuladas: false, estado: 'POR_ACLARAR' } }))
      await navegarSinRecargar(page, '/cumplimiento/coincidencias')
      await navegarSinRecargar(page, `/cumplimiento/coincidencias/${ID}`)
      await expect(page.getByText(/por aclarar/i).first()).toBeVisible()
      await expect(page.getByRole('heading', { name: 'Liberar al negocio' })).toBeVisible()
      await page.evaluate(() => window.scrollTo(0, 0))
      await foto('por-aclarar')
    })
  }
}
