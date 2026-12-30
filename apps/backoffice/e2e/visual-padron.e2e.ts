import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-134 · prueba visual del padrón de participantes en 3 viewports × 2 temas y cuatro estados.
 * **Backend simulado, declarado**: la búsqueda se responde con `page.route` usando datos SINTÉTICOS con la forma de
 * `PaginaDeParticipantes` (identidad.yaml). Prueba diseño, estados y consola; no el comportamiento del servicio.
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const

const FILAS = Array.from({ length: 20 }, (_, i) => ({
  usuarioId: `0b10c0e0-0000-4000-8000-0000000000${10 + i}`,
  codigoPublico: `AP-SINT-${10 + i}`,
  nombreAbreviado: 'Persona S.',
  estado: i % 5 === 1 ? 'SUSPENDIDO' : 'ACTIVO',
  nivelKyc: 'BASICO',
  fechaRegistro: '2026-11-20T14:00:00Z',
  tieneRestriccion: i % 7 === 2,
  tieneBloqueo: false,
  tieneMedidaEnCurso: i % 5 === 1,
}))
const ESTADOS = [
  { nombre: 'datos', status: 200, cuerpo: { filas: FILAS }, demora: 0, espera: /AP-SINT-10/ },
  { nombre: 'vacio', status: 200, cuerpo: { filas: [] }, demora: 0, espera: /Todavía no hay participantes|No hay participantes|ningún participante/i },
  { nombre: 'error', status: 500, cuerpo: { codigo: 'ERROR_INTERNO', mensaje: 'x', trazaId: 'traza-visual' }, demora: 0, espera: /Volver a intentar/ },
  { nombre: 'cargando', status: 200, cuerpo: { filas: [] }, demora: 20_000, espera: /Buscar/ },
] as const

async function abrir(page: Page, estado: (typeof ESTADOS)[number]): Promise<void> {
  await page.route(/\/identidad\/participantes\/busquedas/, async (ruta) => {
    if (estado.demora) await new Promise((r) => setTimeout(r, estado.demora))
    await ruta.fulfill({ status: estado.status, contentType: 'application/json', body: JSON.stringify(estado.cuerpo) }).catch(() => undefined)
  })
  await iniciarSesionDePrueba(page, ['PARTICIPANTES_LEER'])
  await navegarSinRecargar(page, '/cumplimiento/participantes')
  await page.getByLabel('Por qué consultas').fill('Revisión visual de prueba')
  await page.getByRole('button', { name: 'Buscar', exact: true }).click()
}

for (const estado of ESTADOS) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`padrón ${estado.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !/500/.test(m.text())) errores.push(m.text())
        })
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await abrir(page, estado)
        await expect(page.getByText(estado.espera).first()).toBeVisible()
        await page.screenshot({ path: `../../.playwright/visual-padron/${estado.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}

const DESCARGA = [
  { nombre: 'sin-motivo', motivo: '', status: 200, espera: /al menos 10 caracteres\./i },
  { nombre: 'descargado', motivo: 'Revisión visual de prueba', status: 200, espera: /Padrón descargado/ },
  { nombre: 'rechazada', motivo: 'Revisión visual de prueba', status: 429, espera: /tope de consultas por hora/ },
] as const

for (const caso of DESCARGA) {
  for (const viewport of VIEWPORTS) {
    for (const tema of TEMAS) {
      test(`descarga ${caso.nombre} — ${viewport.nombre} × ${tema}`, async ({ page }) => {
        await page.setViewportSize({ width: viewport.width, height: viewport.height })
        await page.emulateMedia({ colorScheme: tema })
        await page.route(/\/identidad\/participantes\/exportaciones/, (ruta) =>
          caso.status === 200
            ? ruta.fulfill({ status: 200, contentType: 'text/csv', body: 'codigoPublico,nombreAbreviado\nAP-SINT-10,Persona S.\n' })
            : ruta.fulfill({ status: caso.status, contentType: 'application/json', body: JSON.stringify({ codigo: 'AP-LIM-01', mensaje: 'x', trazaId: 'traza-visual' }) }),
        )
        await iniciarSesionDePrueba(page, ['PARTICIPANTES_LEER'])
        await navegarSinRecargar(page, '/cumplimiento/participantes')
        if (caso.motivo) await page.getByLabel('Por qué consultas').fill(caso.motivo)
        await page.getByRole('button', { name: 'Descargar padrón' }).click()
        await expect(page.getByText(caso.espera).last()).toBeVisible()
        await page.screenshot({ path: `../../.playwright/visual-padron/descarga-${caso.nombre}.${viewport.nombre}.${tema}.png`, fullPage: true })
      })
    }
  }
}
