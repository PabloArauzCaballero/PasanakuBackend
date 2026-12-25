import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * L6 (2026-12-12) · Sistemas › Despliegues, Respaldos e Incidentes: visual proof in 3 viewports × 2 themes, with
 * horizontal overflow and contrast (axe) checked by `capturar`, and console errors failing the test.
 *
 * **auditoria's answers are a DECLARED DOUBLE** (`page.route`), with the exact contract shapes of `/plataforma/*`.
 * This proves the screens draw what the contract returns; the real path (signed receiver -> table -> GET) is proven
 * by the backend tests and by the host script run against the real service (REPORTE.md). Synthetic data only.
 */
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'TABLERO_SISTEMAS_VER', 'INCIDENTE_GESTIONAR']
const ROL = 'PLATAFORMA'
const AHORA = Date.parse('2026-12-12T16:00:00Z')
const iso = (horasAtras: number) => new Date(AHORA - horasAtras * 3_600_000).toISOString()
const SERVICIOS = ['aportes', 'auditoria', 'entregas', 'grupos', 'kong']
const RESULTADOS = ['EXITOSO', 'EXITOSO', 'EXITOSO', 'FALLIDO', 'EXITOSO', 'CANCELADO']

const HISTORIAL = {
  desde: iso(30 * 24),
  hasta: iso(0),
  items: Array.from({ length: 34 }, (_, i) => ({
    id: `00000000-0000-4000-8000-${String(i).padStart(12, '0')}`,
    servicio: SERVICIOS[i % SERVICIOS.length],
    sha: `${(0xabc1230 + i * 7919).toString(16)}`.slice(0, 7),
    entorno: 'test',
    iniciadoEn: iso(i * 19 + 1),
    terminadoEn: iso(i * 19),
    resultado: RESULTADOS[i % RESULTADOS.length],
    desplegadoPor: 'autodespliegue (sintético)',
    origen: 'AUTODESPLIEGUE',
  })),
}
const RESPALDOS = {
  items: [
    { id: 'r-1', origen: 'despliegue-test', archivo: 'aportaya-74c7578-20261212T150000Z.dump', tamanoBytes: 48_234_112, sha256: 'a'.repeat(64), resultado: 'EXITOSO', tomadoEn: iso(1) },
    { id: 'r-2', origen: 'ensayo-restauracion-sintetico', archivo: 'ensayo-20261212T193223Z.dump', tamanoBytes: 4_931_053, sha256: 'b'.repeat(64), resultado: 'EXITOSO', tomadoEn: iso(3), ultimaRestauracionProbadaEn: iso(2) },
    { id: 'r-3', origen: 'despliegue-test', archivo: 'aportaya-55452bd-20261211T150000Z.dump', tamanoBytes: 0, sha256: 'c'.repeat(64), resultado: 'FALLIDO', tomadoEn: iso(25) },
  ],
}
const INCIDENTES = {
  items: [
    { id: 'i-1', codigo: 'INC-20261212-AB12', titulo: 'Cobros lentos en aportes', severidad: 'SEV2', sistemaAfectado: 'aportes', estado: 'MITIGADO', detectadoEn: iso(5), impactoUsuarios: 40 },
    { id: 'i-2', codigo: 'INC-20261210-0F3C', titulo: 'Kong reiniciándose', severidad: 'SEV1', sistemaAfectado: 'kong', estado: 'RESUELTO', detectadoEn: iso(50), resueltoEn: iso(48), impactoUsuarios: 300 },
  ],
  pagina: 1,
  limite: 100,
  total: 2,
  totalPaginas: 1,
}

async function conDobleDeAuditoria(page: Page) {
  const json = (cuerpo: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  await page.route((u) => u.pathname.endsWith('/api/v1/plataforma/despliegues'), (r) => r.fulfill(json(HISTORIAL)))
  await page.route((u) => u.pathname.endsWith('/api/v1/plataforma/respaldos'), (r) => r.fulfill(json(RESPALDOS)))
  await page.route((u) => u.pathname.endsWith('/api/v1/indicadores/operacion/incidentes'), (r) => r.fulfill(json(INCIDENTES)))
}

function vigilarConsola(page: Page): string[] {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error') errores.push(m.text())
  })
  return errores
}

async function recorrer(page: Page, nombre: string) {
  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) {
    for (const tema of TEMAS) await capturar(page, 'l6', nombre, viewport, tema)
  }
}

test.describe('L6 · Sistemas con /plataforma (doble declarado de auditoria)', () => {
  test('despliegues: historial con línea de tiempo y barras, sin interruptores simulados', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobleDeAuditoria(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/sistemas/despliegues')
    await expect(page.getByRole('heading', { name: /Historial de \d+ días/ })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Línea de tiempo' })).toBeVisible()
    await expect(page.getByText('Los interruptores no están disponibles')).toBeVisible()
    await expect(page.getByRole('switch')).toHaveCount(0)
    await page.getByText('Ver los números como tabla').click()
    await expect(page.getByRole('table', { name: 'Despliegues por servicio en la ventana' })).toBeVisible()
    await recorrer(page, 'despliegues')
    expect(errores).toEqual([])
  })

  test('respaldos: tamaño, huella, resultado y restauración vencida marcada', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobleDeAuditoria(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/sistemas/respaldos')
    await expect(page.getByRole('cell', { name: '46,0 MB' })).toBeVisible()
    await expect(page.getByText('VENCIDA').first()).toBeVisible()
    await recorrer(page, 'respaldos')
    expect(errores).toEqual([])
  })

  test('incidentes: declarar valida en su campo y avanzar ofrece solo la etapa siguiente', async ({ page }) => {
    const errores = vigilarConsola(page)
    await conDobleDeAuditoria(page)
    await abrirSesionDePruebaYNavegar(page, PERMISOS, ROL, '/sistemas/incidentes')
    await expect(page.getByRole('button', { name: 'Pasar a Post mortem' })).toBeVisible()
    await recorrer(page, 'incidentes')
    await page.setViewportSize(VIEWPORTS.escritorio)
    await page.getByRole('button', { name: 'Declarar incidente' }).click()
    const dialogo = page.getByRole('dialog', { name: 'Declarar un incidente' })
    await expect(dialogo).toBeVisible()
    await dialogo.getByLabel('Título').fill('Caí')
    await dialogo.getByRole('button', { name: 'Declarar incidente' }).click()
    // Nothing is sent while invalid: each error sits on its field (rule 95.3.1).
    await expect(dialogo.getByText('Escribí un título de 5 a 160 caracteres.')).toBeVisible()
    await expect(dialogo.getByText('Describí el incidente en al menos 10 caracteres.')).toBeVisible()
    await expect(dialogo.getByText('Elegí la severidad.')).toBeVisible()
    await expect(dialogo.getByLabel('Título')).toHaveValue('Caí')
    await recorrer(page, 'incidentes-declarar')
    expect(errores).toEqual([])
  })
})
