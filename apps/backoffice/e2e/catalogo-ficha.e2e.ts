import { expect, test, type Locator, type Page } from '@playwright/test'
import { TEMAS, capturar } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { CATALOGO, servirCatalogo } from './apoyo/tableros-sinteticos'

/**
 * CU-130 · la ficha de una tabla se puede dejar cuando la tabla no está, y sus partes no se tocan entre sí.
 * **Las respuestas de auditoria son un DOBLE declarado**: prueba la pantalla, no la integración.
 */
const P = 'cu130b'
const CATALOGO_DE_DATOS = '/tablero/catalogo-de-datos'
const SEPARACION_MINIMA = 16

async function abrir(page: Page, ruta: string): Promise<void> {
  await servirCatalogo(page, CATALOGO)
  await iniciarSesionDePrueba(page, ['TABLERO_SISTEMAS_VER', 'CATALOGO_DATOS_EDITAR'])
  await navegarSinRecargar(page, ruta)
}

async function fotos(page: Page, nombre: string): Promise<void> {
  for (const tema of TEMAS) for (const vp of ['movil', 'escritorio'] as const) await capturar(page, P, nombre, vp, tema)
}

/** Los píxeles que hay entre el borde de abajo de una parte y el de arriba de la que sigue. */
async function separacion(arriba: Locator, abajo: Locator): Promise<number> {
  const [a, b] = [await arriba.boundingBox(), await abajo.boundingBox()]
  return b!.y - (a!.y + a!.height)
}

for (const [pantalla, ruta] of [['ficha', ''], ['configurar', '/ficha']] as const) {
  test(`${pantalla}: una tabla que no está se nombra y ofrece volver al catálogo`, async ({ page }) => {
    await abrir(page, `${CATALOGO_DE_DATOS}/aportes/no_existe${ruta}`)
    await expect(page.getByRole('heading', { level: 1, name: 'aportes.no_existe' })).toBeVisible()
    await expect(page.getByText('Esta tabla no está en el catálogo')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Volver a intentar' })).toHaveCount(0)
    await fotos(page, `${pantalla}-no-existe`)

    await page.getByRole('button', { name: 'Volver al catálogo' }).click()
    await expect(page).toHaveURL(new RegExp(`${CATALOGO_DE_DATOS}$`))
    await expect(page.getByRole('heading', { level: 1, name: 'Catálogo de datos' })).toBeVisible()
  })
}

test('ficha: la cabecera, las pestañas y el contenido van separados, y las cinco cifras llevan icono', async ({ page }) => {
  await abrir(page, `${CATALOGO_DE_DATOS}/aportes/pago?vista=columnas`)
  const cifras = page.locator('ap-vista-columnas ap-tarjeta-kpi')
  await expect(cifras).toHaveCount(5)
  await fotos(page, 'ficha-columnas')
  await expect(cifras.filter({ has: page.locator('ap-icono') })).toHaveCount(5)
  const [cabecera, pestanas, panel] = [page.locator('ap-ficha-de-tabla ap-cabecera-de-pagina'), page.locator('ap-ficha-de-tabla ap-pestanas'), page.getByRole('tabpanel')]
  for (const width of [360, 1280]) {
    await page.setViewportSize({ width, height: 900 })
    expect(await separacion(cabecera, pestanas), `cabecera y pestañas a ${width}`).toBeGreaterThanOrEqual(SEPARACION_MINIMA)
    expect(await separacion(pestanas, panel), `pestañas y contenido a ${width}`).toBeGreaterThanOrEqual(SEPARACION_MINIMA)
  }
})

test('configurar: la cabecera y el formulario van separados', async ({ page }) => {
  await abrir(page, `${CATALOGO_DE_DATOS}/aportes/pago/ficha`)
  await expect(page.getByRole('heading', { level: 1, name: 'Configurar tabla' })).toBeVisible()
  await fotos(page, 'configurar')
  const pantalla = page.locator('ap-pantalla-de-ficha-de-gobierno')
  expect(await separacion(pantalla.locator('ap-cabecera-de-pagina'), pantalla.locator('form'))).toBeGreaterThanOrEqual(SEPARACION_MINIMA)
})

test('esquemas y tablas: se ven enteros en celular y escritorio', async ({ page }) => {
  await abrir(page, `${CATALOGO_DE_DATOS}?vista=esquemas`)
  await expect(page.getByRole('list', { name: /esquemas/i }).getByRole('listitem').first()).toBeVisible()
  await fotos(page, 'esquemas')
  await page.getByRole('tab', { name: /Tablas/ }).click()
  await expect(page.locator('ap-paginacion')).toBeVisible()
  await fotos(page, 'tablas')
  expect(await separacion(page.locator('ap-tabla-de-datos'), page.locator('ap-paginacion'))).toBeGreaterThanOrEqual(SEPARACION_MINIMA)
})
