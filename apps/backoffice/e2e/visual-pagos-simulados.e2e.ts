import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { permisosDeCargo } from './apoyo/cargos'

/**
 * EJEC-18 · prueba visual de «Pagos simulados» (Operación → Pagos simulados) en 3 viewports × 2 temas,
 * animaciones off: con pagos (y el resultado de un envío), vacío que orienta, producción (404 ⇒ «no encontrada»,
 * R18-01) y el detalle del grupo con y sin simulador (el enlace solo aparece si la sonda responde 200).
 * **Backend simulado, declarado**: las respuestas se sirven con `page.route` y datos SINTÉTICOS con la forma de
 * aportes.yaml / grupos.yaml y, para recargas y retiros, la de
 * nucleo-financiero.yaml. Prueba diseño, estados y consola; no el comportamiento del servicio (eso lo prueban
 * `PagosSimuladosWebTest`, `CU100SimularPagosDePasarelaTest` y `CU11SimulacionDeOperacionTest`).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 360, height: 800 },
  { nombre: 'tablet', width: 768, height: 1024 },
  { nombre: 'escritorio', width: 1280, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const GRUPO = '0e180000-0000-4000-8000-0000000000a1'
const PERIODO = '0e180000-0000-4000-8000-0000000000b1'
const pago = (n: number, estadoAviso: string) => ({
  pagoId: `0e180000-0000-4000-8000-0000000000c${n}`,
  obligacionId: `0e180000-0000-4000-8000-0000000000d${n}`,
  periodoId: PERIODO,
  monto: { monto: '250.00', moneda: 'BOB' },
  estadoAviso,
})
const PAGOS = { items: [pago(1, 'SIN_AVISO'), pago(2, 'SIN_AVISO'), pago(3, 'PROCESADO')] }
const GRUPOS = [{ grupoId: GRUPO, nombre: 'Grupo sintético', codigo: 'GRP-E18', estado: 'ACTIVO' }]
const DETALLE = {
  grupo: { ...GRUPOS[0], montoAporte: '250.00', moneda: 'BOB', periodicidad: 'MENSUAL', cuposTotales: 3, cuposOcupados: 2, fechaInicio: '2026-11-01' },
  cupos: [
    { numero: 1, estado: 'OCUPADO', alias: 'Participante sintético A', estadoParticipante: 'ACTIVO', esOrganizador: true },
    { numero: 2, estado: 'OCUPADO', alias: 'Participante sintético B', estadoParticipante: 'ACTIVO', esOrganizador: false },
    { numero: 3, estado: 'LIBRE', alias: null, estadoParticipante: null, esOrganizador: false },
  ],
}
const DIR = '../../.playwright/backoffice/visual/pagos-simulados'
const json = (page: Page, patron: RegExp, cuerpo: unknown, status = 200) =>
  page.route(patron, (r) => r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

async function abrir(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/40[0-9]|50[0-9]|Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await json(page, /\/grupos\/backoffice(\?|$)/, GRUPOS)
  await iniciarSesionDePrueba(page, permisosDeCargo('ADMIN_PLATAFORMA'))
  await navegarSinRecargar(page, `/operacion/pagos-simulados?grupo=${GRUPO}`)
  return errores
}

async function abrirDetalle(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number]): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/40[0-9]|50[0-9]|Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, permisosDeCargo('ADMIN_PLATAFORMA'))
  await navegarSinRecargar(page, `/grupos/${GRUPO}`)
  return errores
}

const orden = (n: number, monto: string) => ({ ordenId: `0e18000${n}-0000-4000-8000-0000000000e1`, monto: { monto, moneda: 'BOB' }, solicitadaEn: '2026-12-25T13:00:00Z' })
const ORDENES = { items: [orden(1, '1250.00'), orden(2, '80.50')], proximoFecha: null, proximoId: null }

async function abrirComoTesoreria(page: Page, v: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], simula: boolean): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error' && !/40[0-9]|50[0-9]|Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  await page.setViewportSize({ width: v.width, height: v.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await json(page, /\/pagos-de-prueba\/operacion\/(recargas|retiros)(\?|$)/, simula ? ORDENES : { codigo: 'AP-VAL-05' }, simula ? 200 : 404)
  await json(page, /\/billetera\/simulaciones$/, { recargas: simula, retiros: simula })
  await json(page, /\/aportes\/simulador-de-pagos$/, { disponible: simula })
  await json(page, /\/pagos-de-prueba\/operacion\/retiros\/[^/]+\/desembolso$/, { ordenId: ORDENES.items[0].ordenId, estado: 'RECHAZADA' })
  await iniciarSesionDePrueba(page, permisosDeCargo('TESORERIA'))
  await navegarSinRecargar(page, '/operacion/pagos-simulados')
  return errores
}

for (const v of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`con pagos y resultado del envío — ${v.nombre} × ${tema}`, async ({ page }) => {
      await json(page, new RegExp(`/qr/simulador/grupos/${GRUPO}/pagos$`), PAGOS)
      await json(page, new RegExp(`/qr/simulador/grupos/${GRUPO}/avisos-de-pago$`), {
        resultados: [
          { pagoId: PAGOS.items[0].pagoId, estado: 'PROCESADO' },
          { pagoId: PAGOS.items[1].pagoId, estado: 'DUPLICADO' },
        ],
      })
      const errores = await abrir(page, v, tema)
      await expect(page.getByText('Entorno de prueba: pagos simulados.')).toBeVisible()
      await expect(page.getByText('Esperando aviso').first()).toBeVisible()
      await page.screenshot({ path: `${DIR}/con-pagos.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      await page.getByRole('button', { name: 'Simular todos los pendientes' }).click()
      await expect(page.getByText('Ya tenía un aviso (no se duplicó)', { exact: false })).toBeVisible()
      await page.screenshot({ path: `${DIR}/resultado.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })

    test(`vacío que orienta — ${v.nombre} × ${tema}`, async ({ page }) => {
      await json(page, new RegExp(`/qr/simulador/grupos/${GRUPO}/pagos$`), { items: [] })
      const errores = await abrir(page, v, tema)
      await expect(page.getByText('Este grupo no tiene pagos esperando a la pasarela simulada.').first()).toBeVisible()
      await page.screenshot({ path: `${DIR}/vacio.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })

    test(`producción (404): la ruta directa dice «no encontrada», sin rótulo de prueba — ${v.nombre} × ${tema}`, async ({ page }) => {
      // R18-01 · EJEC-18c: antes la pantalla montaba con «Entorno de prueba…» y decía «no tiene pasarela simulada».
      await json(page, new RegExp(`/qr/simulador/grupos/${GRUPO}/pagos$`), { codigo: 'AP-GEN-404', mensaje: 'no encontrado', trazaId: 'tz-e18' }, 404)
      const errores = await abrir(page, v, tema)
      await expect(page.getByRole('heading', { name: 'No encontramos esta página' })).toBeVisible()
      await expect(page.getByText('Entorno de prueba')).toHaveCount(0)
      await expect(page.getByRole('button', { name: 'Simular todos los pendientes' })).toHaveCount(0)
      await page.screenshot({ path: `${DIR}/no-encontrada.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })

    for (const [caso, estado, cuerpo] of [['con-simulador', 200, { items: [] }], ['sin-simulador', 404, { codigo: 'AP-GEN-404' }]] as const) {
      test(`detalle del grupo ${caso} (sonda ${estado}) — ${v.nombre} × ${tema}`, async ({ page }) => {
        await json(page, new RegExp(`/qr/simulador/grupos/${GRUPO}/pagos$`), cuerpo, estado)
        await json(page, new RegExp(`/grupos/backoffice/${GRUPO}$`), DETALLE)
        const errores = await abrirDetalle(page, v, tema)
        await expect(page.getByRole('heading', { name: 'Grupo sintético' })).toBeVisible()
        await expect(page.getByRole('link', { name: 'Cargar pagos simulados (solo entorno de prueba)' })).toHaveCount(estado === 200 ? 1 : 0)
        await page.screenshot({ path: `${DIR}/detalle-${caso}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }

    test(`recargas y retiros: menú, acción y vacío — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrirComoTesoreria(page, v, tema, true)
      await expect(page.getByText('Recargas esperando el pago').first()).toBeVisible()
      await page.screenshot({ path: `${DIR}/recargas.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      await page.getByRole('radio', { name: 'Retiros' }).click()
      await page.getByRole('button', { name: /^Rechazar/ }).first().click()
      await expect(page.getByText('volvió al saldo de la persona', { exact: false })).toBeVisible()
      await page.screenshot({ path: `${DIR}/retiros.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
      if (v.nombre !== 'escritorio') await page.getByRole('button', { name: 'Abrir el menú' }).click()
      await expect(page.getByRole('link', { name: 'Pagos simulados' }).first()).toBeVisible()
      await page.screenshot({ path: `${DIR}/menu.${v.nombre}.${tema}.png`, animations: 'disabled' })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })

    test(`producción: el menú de Tesorería no ofrece el simulador — ${v.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrirComoTesoreria(page, v, tema, false)
      await expect(page.getByRole('heading', { name: 'No encontramos esta página' })).toBeVisible()
      if (v.nombre !== 'escritorio') await page.getByRole('button', { name: 'Abrir el menú' }).click()
      await expect(page.getByRole('link', { name: 'Recargas de saldo' }).first()).toBeVisible()
      await expect(page.getByText('Pagos simulados')).toHaveCount(0) // ni en el menú ni en las migas
      await page.screenshot({ path: `${DIR}/menu-produccion.${v.nombre}.${tema}.png`, animations: 'disabled' })
      expect(errores, 'consola sin errores inesperados').toEqual([])
    })
  }
}

// El servidor pide PAGO_SIMULAR: ni el código del rol administrador sin sus permisos ni un cargo de operaciones lo tienen.
for (const [quien, permisos] of [['solo el código ADMIN_PLATAFORMA', ['ver:operacion', 'ADMIN_PLATAFORMA']], ['OPERATIONS_MANAGER', permisosDeCargo('OPERATIONS_MANAGER')]] as const) {
  test(`sin PAGO_SIMULAR no se entra: ${quien}`, async ({ page }) => {
    await iniciarSesionDePrueba(page, permisos)
    await navegarSinRecargar(page, `/operacion/pagos-simulados?grupo=${GRUPO}`)
    await expect(page).toHaveURL(/\/tablero$/)
    await expect(page.getByText('Entorno de prueba: pagos simulados.')).toHaveCount(0)
  })
}
