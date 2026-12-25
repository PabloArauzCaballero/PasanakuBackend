import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * L7 (2026-12-12) · visual proof of Sistemas › Servicios y SLO: the combined state «Operativo · SLO incumplido» in the
 * list and the service card in its drawer, in 3 viewports × 2 themes, plus the card's error state.
 * **Simulated backend, declared**: both endpoints are answered with `page.route` and SYNTHETIC data shaped like the
 * auditoria contract (`consultarSaludDeServicios`, `obtenerFichaDeServicio`). It proves layout, states, keyboard and
 * console, not the service. Screenshots go to `.playwright/backoffice/visual/servicios-slo/` (gitignored, rule 95.7.1).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
// ADMIN_PLATAFORMA: the catalogue role that opens Sistemas (guardia-rol-sistemas.ts reads it from the permissions).
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'TABLERO_SISTEMAS_VER', 'ADMIN_PLATAFORMA']

const SALUD = {
  consultadoEn: '2026-12-12T15:00:00Z',
  objetivoSlo: '99.5',
  servicios: [
    { servicio: 'kyc', estado: 'ARRIBA', latenciaMs: 7, disponibilidad30d: '97.00', presupuestoErrorRestante: '-500.0', minutosMedidos30d: 43200, ultimaInterrupcion: '2026-12-11T09:12:00Z' },
    { servicio: 'aportes', estado: 'ARRIBA', latenciaMs: 12, disponibilidad30d: '99.90', presupuestoErrorRestante: '80.0', minutosMedidos30d: 43200, ultimaInterrupcion: '2026-12-02T03:04:00Z' },
    { servicio: 'erp', estado: 'DEGRADADO', latenciaMs: 40, disponibilidad30d: '99.20', presupuestoErrorRestante: '-60.0', minutosMedidos30d: 43200 },
    { servicio: 'inversiones', estado: 'CAIDO' },
  ],
}
const FICHA_KYC = {
  id: 'kyc',
  nombre: 'Servicio kyc',
  proposito: 'Expediente de identidad (dato sintético para la prueba visual).',
  lenguaje: 'Java 21',
  stack: ['Java 21', 'Spring Boot 3.5.16', 'jOOQ 3.20.5', 'Outbox → Kafka'],
  esquema: 'kyc',
  rolDeBase: 'svc_kyc',
  prefijos: ['/kyc', '/identidad/verificaciones'],
  contrato: { ruta: 'servicios/kyc/src/main/resources/openapi/kyc.yaml', titulo: 'kyc', version: '1.1.0', rutas: 14 },
  salud: SALUD.servicios[0],
  objetivoSlo: '99.5',
  sloIncumplido: true,
  incidentes: [
    { id: '00000000-0000-4000-8000-000000000001', codigo: 'INC-SINT-1', titulo: 'Readiness intermitente (sintético)', severidad: 'SEV2', sistemaAfectado: 'kyc', estado: 'RESUELTO', detectadoEn: '2026-12-11T09:12:00Z', resueltoEn: '2026-12-11T10:00:00Z', impactoUsuarios: 0 },
  ],
  fuentes: { esquema: 'README.md', modulo: 'ADR-014' },
}

const json = (page: Page, patron: RegExp, status: number, cuerpo: unknown) =>
  page.route(patron, (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

async function abrir(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], ficha: { status: number; cuerpo: unknown }) {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/500|Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await json(page, /\/indicadores\/operacion\/servicios$/, 200, SALUD)
  await json(page, /\/indicadores\/operacion\/servicios\/[a-z-]+$/, ficha.status, ficha.cuerpo)
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema })
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, '/sistemas/servicios')
  return errores
}
const captura = (page: Page, nombre: string, viewport: (typeof VIEWPORTS)[number], tema: string) =>
  page.screenshot({ path: `../../.playwright/backoffice/visual/servicios-slo/${nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled', fullPage: nombre === 'lista' })

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`lista con «Operativo · SLO incumplido» — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema, { status: 200, cuerpo: FICHA_KYC })
      await expect(page.getByText('Operativo · SLO incumplido').first()).toBeVisible()
      await expect(page.getByText('Degradado · SLO incumplido').first()).toBeVisible()
      await captura(page, 'lista', viewport, tema)
      expect(errores).toEqual([])
    })

    test(`ficha de kyc con teclado — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema, { status: 200, cuerpo: FICHA_KYC })
      const abrirFicha = page.getByRole('button', { name: 'Ver la ficha de kyc' })
      await abrirFicha.focus()
      await page.keyboard.press('Enter')
      const cajon = page.getByRole('dialog', { name: 'Ficha de kyc' })
      await expect(cajon).toBeVisible()
      await expect(cajon.getByText('Outbox → Kafka')).toBeVisible()
      await expect(cajon.getByText('SLO incumplido: el presupuesto de error se agotó')).toBeVisible()
      await expect(cajon.getByText('INC-SINT-1')).toBeVisible()
      await captura(page, 'ficha', viewport, tema)
      await page.keyboard.press('Escape')
      await expect(cajon).toBeHidden()
      await expect(abrirFicha).toBeFocused()
      expect(errores).toEqual([])
    })
  }
}

test('ficha en error: mensaje accionable con reintento, sin el error crudo — escritorio × light', async ({ page }) => {
  const errores = await abrir(page, VIEWPORTS[2], 'light', { status: 500, cuerpo: { codigo: 'AP-X', trazaId: 'traza-visual' } })
  await page.getByRole('button', { name: 'Ver la ficha de kyc' }).click()
  const cajon = page.getByRole('dialog', { name: 'Ficha de kyc' })
  await expect(cajon.getByRole('alert')).toBeVisible()
  await expect(cajon.getByRole('button', { name: /intentar/i })).toBeVisible()
  await expect(cajon).not.toContainText('AP-X')
  await captura(page, 'ficha-error', VIEWPORTS[2], 'light')
  expect(errores).toEqual([])
})
