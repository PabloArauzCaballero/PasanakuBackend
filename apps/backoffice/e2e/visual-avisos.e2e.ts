import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * CU-180 a CU-182 · avisos al teléfono: lista, editor con vista previa y ficha con resultados, en 3 viewports × 2 temas,
 * con desborde y contraste medidos por `capturar`. **Las respuestas son un DOBLE DECLARADO** con la forma de
 * `notificaciones.yaml`; permisos y persistencia los prueban `CampanasPushWebTest` y `CU180CampanaPushTest`.
 * Datos sintéticos.
 */
const ID = 'e8000000-0000-4000-8000-000000000001'
const aviso = (p: object = {}) => ({
  campanaId: ID, nombre: 'Novedades de enero', titulo: 'Empezá el año con tu pasanaku', cuerpo: 'Hay grupos nuevos para sumarte. Miralos cuando quieras.', ruta: '/pasanaku', publico: 'TODOS', objetivo: 'INFORMAR', estado: 'BORRADOR', edicion: 1, creadaEn: '2026-12-25T15:00:00Z', creadaPorMi: false, ...p,
})
const MEDIDAS = [
  ['ELEGIDOS', 'Personas elegidas', 'Personas del público que habían aceptado avisos comerciales al empezar el envío.', 1250],
  ['ACEPTADOS', 'Aceptados por el proveedor', 'Avisos que Firebase o Apple aceptaron para entregar. No quiere decir que llegaron.', 1180],
  ['RECIBIDOS', 'Recibidos y vistos', 'Ni Firebase ni Apple informan de forma completa si el aviso llegó o se vio.', undefined],
  ['TOCADOS', 'Tocados', 'Personas que tocaron el aviso y entraron a la app. Cada una cuenta una vez.', 96],
].map(([codigo, nombre, definicion, valor]) => ({ codigo, nombre, definicion, valor }))

const POLITICA = { descansoDesde: '20:00', descansoHasta: '09:00', maximoEnvios: 2, ventanaDias: 7, provisoria: false }
const CAMBIO = { id: ID, descansoDesde: '21:00', descansoHasta: '08:00', maximoEnvios: 1, ventanaDias: 7, esPropia: false, propuestaEn: '2026-12-25T15:00:00Z' }

type Doble = { lista?: object[]; uno?: object; cae?: boolean; politica?: object }

async function abrir(page: Page, permisos: string[], ruta: string, doble: Doble = {}): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route((u) => u.pathname.includes('/api/v1/campanas-push'), (r) => {
    const camino = new URL(r.request().url()).pathname.split('/campanas-push')[1]
    const cuerpo =
      camino === '' ? { items: doble.lista ?? [] }
      : camino === '/politica' ? (doble.politica ?? POLITICA)
      : camino === '/publicos' ? { items: [
          { codigo: 'TODOS', nombre: 'Todas las personas que aceptaron avisos', descripcion: 'Quienes dieron permiso para recibir novedades y ofertas en su teléfono.', personas: 1250 },
          { codigo: 'ANDROID', nombre: 'Quienes usan Android', descripcion: 'De esas personas, las que usan Android.', personas: 1100 },
          { codigo: 'IOS', nombre: 'Quienes usan iPhone', descripcion: 'De esas personas, las que usan iPhone.', personas: 150 },
          { codigo: 'TOCARON_ANTES', nombre: 'Quienes ya se interesaron', descripcion: 'Personas que tocaron alguno de tus avisos anteriores.', personas: 0 },
        ] }
      : camino.endsWith('/resultados') ? { medidas: MEDIDAS }
      : (doble.uno ?? aviso())
    return doble.cae ? r.fulfill({ status: 403, contentType: 'application/json', body: '{}' }) : r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  })
  await abrirSesionDePruebaYNavegar(page, ['ver:publicidad', ...permisos], 'oficial', ruta)
  return errores
}

async function recorrer(page: Page, nombre: string): Promise<void> {
  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) for (const tema of TEMAS) await capturar(page, 'avisos', nombre, viewport, tema)
}

test('lista con avisos y la política a la vista', async ({ page }) => {
  const errores = await abrir(page, ['PUSH_CAMPANA_GESTIONAR'], '/publicidad/avisos', { lista: [aviso(), aviso({ campanaId: ID.replace(/1$/, '2'), nombre: 'Recordatorio de aportes', estado: 'EN_REVISION', programadaPara: '2026-12-30T14:00:00Z' })] })
  await expect(page.getByRole('link', { name: 'Novedades de enero' })).toBeVisible()
  await expect(page.getByText('No sale nada entre las 20:00 y las 09:00')).toBeVisible()
  await recorrer(page, 'lista')
  expect(errores, 'consola sin errores').toEqual([])
})

test('lista vacía: orienta y ofrece escribir el primero', async ({ page }) => {
  await abrir(page, ['PUSH_CAMPANA_GESTIONAR'], '/publicidad/avisos')
  await expect(page.getByText('Todavía no hay avisos.')).toBeVisible()
  await recorrer(page, 'vacia')
})

test('lista con error: se dice y se puede reintentar', async ({ page }) => {
  await abrir(page, ['PUSH_CAMPANA_GESTIONAR'], '/publicidad/avisos', { cae: true })
  await expect(page.getByRole('button', { name: 'Volver a intentar' }).first()).toBeVisible()
  await recorrer(page, 'error')
})

test('escribir: la vista previa acompaña y el descanso se avisa', async ({ page }) => {
  const errores = await abrir(page, ['PUSH_CAMPANA_GESTIONAR'], '/publicidad/avisos/nuevo')
  await page.getByLabel('Nombre para encontrarlo').fill('Novedades de enero')
  await page.getByLabel('Título').fill('Empezá el año con tu pasanaku')
  await page.getByLabel('Mensaje').fill('Hay grupos nuevos para sumarte. Miralos cuando quieras.')
  await page.getByText('Un día y una hora').click()
  await page.getByRole('textbox', { name: 'Día' }).fill('2027-01-10')
  await page.getByLabel('Hora (La Paz)').selectOption('21:00')
  await expect(page.getByText('va a salir a las 09:00')).toBeVisible()
  await expect(page.getByLabel('Vista previa del aviso').getByText('Empezá el año con tu pasanaku')).toBeVisible()
  await recorrer(page, 'editor')
  expect(errores, 'consola sin errores').toEqual([])
})

test('ficha enviada: cada número con su definición, y lo que no se mide lo dice', async ({ page }) => {
  const errores = await abrir(page, ['PUSH_CAMPANA_GESTIONAR'], `/publicidad/avisos/${ID}`, { uno: aviso({ estado: 'ENVIADA', empezoEn: '2026-12-26T14:00:00Z', terminoEn: '2026-12-26T14:10:00Z' }) })
  await expect(page.getByText('Sin medición')).toBeVisible()
  await recorrer(page, 'ficha')
  expect(errores, 'consola sin errores').toEqual([])
})

test('aprobar: antes de confirmar se ve a cuántas personas sale', async ({ page }) => {
  await abrir(page, ['PUSH_CAMPANA_APROBAR'], `/publicidad/avisos/${ID}`, { uno: aviso({ estado: 'EN_REVISION' }) })
  await page.getByRole('button', { name: 'Aprobar' }).click()
  await expect(page.getByRole('dialog').getByText('Va a salir a 1.250 personas.')).toBeVisible()
  await recorrer(page, 'aprobar')
})

test('cambiar el horario: lo pedido no rige hasta que otra persona lo aprueba, y se decide con teclado', async ({ page }) => {
  const errores = await abrir(page, ['PUSH_CAMPANA_APROBAR'], '/publicidad/avisos', { politica: { ...POLITICA, propuesta: CAMBIO } })
  await expect(page.getByText('Cambio pedido, todavía no rige')).toBeVisible()
  await recorrer(page, 'politica-pedida')
  const aprobar = page.getByRole('button', { name: 'Aprobar el cambio' })
  await aprobar.focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog').getByText(/Desde ahora: .*21:00/)).toBeVisible()
  await recorrer(page, 'politica-aprobar')
  await page.keyboard.press('Escape')
  await expect(aprobar).toBeFocused()
  expect(errores, 'consola sin errores').toEqual([])
})

test('quien solo aprueba no llega al editor', async ({ page }) => {
  await abrir(page, ['PUSH_CAMPANA_APROBAR'], '/publicidad/avisos/nuevo')
  await expect(page).toHaveURL(/tablero/)
})
