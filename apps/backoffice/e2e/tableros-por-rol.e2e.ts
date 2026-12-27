import { expect, test, type Page } from '@playwright/test'
import { capturar, todas } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { CATALOGO, COMERCIAL, ENDPOINTS, FINANCIERO, SISTEMAS, VACIO, servir, servirCatalogo, type Respuesta } from './apoyo/tableros-sinteticos'

/**
 * Tableros por rol (H9) · recorrido y prueba visual de los tres tableros y del catálogo de datos: guardas `canMatch`
 * reales, login real de CU-04 contra Prism (`apoyo/sesion-e2e.ts`) y la pantalla real. **Las respuestas de auditoria
 * son un DOBLE declarado** (`apoyo/tableros-sinteticos.ts`): esto prueba la pantalla y su apariencia, NO la
 * integración con el backend real, que sigue pendiente de la pila (ver REPORTE).
 *
 * Capturas: los tres viewports y los dos temas con datos; «vacío», «error» y «cargando» en móvil claro y escritorio
 * oscuro. Cada captura además falla si la página desplaza en horizontal o si axe mide un contraste insuficiente.
 */
const P = 'h9'

async function abrir(page: Page, permiso: string, ruta: string, respuestas: Partial<Record<Parameters<typeof servir>[1], Respuesta>>) {
  for (const [r, resp] of Object.entries(respuestas)) await servir(page, r as Parameters<typeof servir>[1], resp!)
  await iniciarSesionDePrueba(page, [permiso])
  await navegarSinRecargar(page, ruta)
}

const TABLEROS = [
  { tipo: 'financiero', permiso: 'TABLERO_FINANCIERO_VER', titulo: 'Tablero financiero', datos: FINANCIERO, cifra: '184.500,00' },
  { tipo: 'comercial', permiso: 'TABLERO_COMERCIAL_VER', titulo: 'Tablero comercial', datos: COMERCIAL, cifra: '3.180' },
  { tipo: 'sistemas', permiso: 'TABLERO_SISTEMAS_VER', titulo: 'Tablero de sistemas', datos: SISTEMAS, cifra: '187,5 ms' },
] as const

for (const t of TABLEROS) {
  test.describe(`tablero ${t.tipo}`, () => {
    const extra = t.tipo === 'sistemas' ? { '/indicadores/operacion/endpoints': { cuerpo: ENDPOINTS } } : {}

    test('con datos: las cifras del período, lo suprimido y lo que no llegó se distinguen', async ({ page }) => {
      await abrir(page, t.permiso, `/tablero/${t.tipo}`, { '/indicadores': { cuerpo: t.datos }, ...extra })
      await expect(page.getByRole('heading', { level: 1, name: t.titulo })).toBeVisible()
      await expect(page.getByText(t.cifra).first()).toBeVisible()
      await todas(page, P, `${t.tipo}-datos`)
    })

    if (t.tipo === 'financiero') {
      test('evolución: se recorre con el teclado, dice el hueco y la tabla trae lo mismo', async ({ page }) => {
        await abrir(page, t.permiso, '/tablero/financiero', { '/indicadores': { cuerpo: t.datos } })
        const tarjeta = page.locator('[data-indicador="SALDO_CARGADO"]').first()
        const grafico = tarjeta.getByRole('slider', { name: 'Evolución de Saldo cargado (BOB)' })
        await expect(tarjeta.getByText('Hay datos desde septiembre de 2025')).toBeVisible()
        await expect(tarjeta.getByText('Mismo mes del año pasado: Bs 98.000,00')).toBeVisible()
        await grafico.focus()
        await expect(grafico).toHaveAttribute('aria-valuetext', /septiembre de 2026: Bs 184\.500,00/)
        for (let i = 0; i < 6; i++) await page.keyboard.press('ArrowLeft')
        await expect(grafico).toHaveAttribute('aria-valuetext', 'marzo de 2026: Sin datos publicados')
        await tarjeta.getByText('Ver en tabla').click()
        await expect(tarjeta.getByRole('row')).toHaveCount(14)
        await expect(tarjeta.getByRole('row', { name: 'marzo de 2026 Sin datos publicados' })).toBeVisible()
        await capturar(page, P, 'financiero-evolucion', 'movil', 'light')
        await capturar(page, P, 'financiero-evolucion', 'escritorio', 'dark')
      })
    }

    test('vacío: el período sin indicadores orienta, no muestra ceros', async ({ page }) => {
      await abrir(page, t.permiso, `/tablero/${t.tipo}`, { '/indicadores': { cuerpo: VACIO }, ...extra })
      await expect(page.getByText(/Todavía no hay indicadores de este período/)).toBeVisible()
      await capturar(page, P, `${t.tipo}-vacio`, 'movil', 'light')
      await capturar(page, P, `${t.tipo}-vacio`, 'escritorio', 'dark')
    })

    test('error: un 500 no muestra el detalle interno y ofrece volver a intentar', async ({ page }) => {
      await abrir(page, t.permiso, `/tablero/${t.tipo}`, { '/indicadores': { estado: 500 }, ...extra })
      await expect(page.getByRole('button', { name: 'Volver a intentar' }).first()).toBeVisible()
      await expect(page.getByText('detalle interno')).toHaveCount(0)
      await capturar(page, P, `${t.tipo}-error`, 'movil', 'light')
      await capturar(page, P, `${t.tipo}-error`, 'escritorio', 'dark')
    })

    test('cargando: dice qué consulta mientras espera', async ({ page }) => {
      await abrir(page, t.permiso, `/tablero/${t.tipo}`, { '/indicadores': { colgar: true }, ...extra })
      await expect(page.locator('[role=status][aria-label="Consultando los indicadores"]').first()).toBeVisible()
      await capturar(page, P, `${t.tipo}-cargando`, 'movil', 'light')
      await capturar(page, P, `${t.tipo}-cargando`, 'escritorio', 'dark')
    })
  })
}

test('lo que no cierra va arriba, y con el teclado lleva a su tarjeta', async ({ page }) => {
  await abrir(page, 'TABLERO_FINANCIERO_VER', '/tablero/financiero', { '/indicadores': { cuerpo: FINANCIERO } })
  const primero = page.getByRole('region', { name: 'Para mirar primero' }).getByRole('button')
  await expect(primero).toHaveCount(3)
  await expect(primero.first()).toContainText('Falta plata')
  await primero.first().focus()
  await page.keyboard.press('Enter')
  const tarjeta = page.locator('[data-indicador] .tarjeta:focus')
  await expect(tarjeta).toContainText('Falta plata')
  await expect(tarjeta).toBeInViewport()
})

test.describe('catálogo de datos', () => {
  test('lista con datos y ficha de una tabla, con su sensibilidad y relaciones', async ({ page }) => {
    await servirCatalogo(page, CATALOGO)
    await abrir(page, 'TABLERO_SISTEMAS_VER', '/tablero/catalogo-de-datos', {})
    await expect(page.getByRole('heading', { level: 1, name: 'Catálogo de datos' })).toBeVisible()
    await expect(page.locator('ap-tabla-de-datos .total')).toHaveText(String(CATALOGO.tablas.length))
    await todas(page, P, 'catalogo-datos')

    await page.getByRole('searchbox').fill('obligación aporte')
    await expect(page.getByRole('link', { name: 'obligacion_aporte', exact: true })).toBeVisible()
    await page.getByRole('link', { name: 'obligacion_aporte', exact: true }).click()
    await expect(page.getByRole('heading', { level: 1 })).toContainText('obligacion_aporte')
    await expect(page.getByText(/Sí · \d+ columnas?/).first()).toBeVisible()
    await todas(page, P, 'catalogo-ficha')
  })

  test('buscar y tocar una fila enseguida abre la ficha, y al volver atrás la búsqueda está aplicada', async ({ page }) => {
    await servirCatalogo(page, CATALOGO)
    await abrir(page, 'TABLERO_SISTEMAS_VER', '/tablero/catalogo-de-datos', {})
    const fila = page.getByRole('link', { name: 'obligacion_aporte', exact: true })
    await expect(fila).toBeVisible()
    await page.getByRole('searchbox').fill('obligación aporte')
    await fila.click()
    await expect(page.getByRole('heading', { level: 1 })).toContainText('obligacion_aporte')
    await page.goBack()
    await expect(page).toHaveURL(/catalogo-de-datos\?q=obligaci/)
    await expect(page.getByRole('searchbox')).toHaveValue('obligación aporte')
  })

  test('vacío de búsqueda y error del catálogo', async ({ page }) => {
    await servirCatalogo(page, CATALOGO)
    await abrir(page, 'TABLERO_SISTEMAS_VER', '/tablero/catalogo-de-datos?q=zzz-inexistente', {})
    await expect(page.getByText(/Ninguna tabla coincide con la búsqueda/).first()).toBeVisible()
    await capturar(page, P, 'catalogo-vacio', 'movil', 'light')
    await capturar(page, P, 'catalogo-vacio', 'escritorio', 'dark')
  })

  test('error: un 403 del catálogo no muestra el detalle interno', async ({ page }) => {
    await servirCatalogo(page, CATALOGO, { estado: 403 })
    await abrir(page, 'TABLERO_SISTEMAS_VER', '/tablero/catalogo-de-datos', {})
    await expect(page.getByRole('button', { name: 'Volver a intentar' }).first()).toBeVisible()
    await expect(page.getByText('detalle interno')).toHaveCount(0)
    await capturar(page, P, 'catalogo-error', 'movil', 'light')
    await capturar(page, P, 'catalogo-error', 'escritorio', 'dark')
  })
})

test.describe('del número a su lista', () => {
  const tarjeta = (page: Page) => page.locator('[data-indicador="SALDO_CARGADO"]').first()

  test('con permiso, el enlace abre la lista real', async ({ page }) => {
    await servir(page, '/indicadores', { cuerpo: FINANCIERO })
    await iniciarSesionDePrueba(page, ['TABLERO_FINANCIERO_VER', 'ver:operacion', 'RECARGA_VER'])
    await navegarSinRecargar(page, '/tablero/financiero')
    const enlace = tarjeta(page).getByRole('link', { name: 'Ver recargas de saldo' })
    await capturar(page, P, 'financiero-listas', 'movil', 'light')
    await capturar(page, P, 'financiero-listas', 'escritorio', 'dark')
    await enlace.focus()
    await page.keyboard.press('Enter')
    await expect(page).toHaveURL(/\/operacion\/recargas$/)
  })

  test('sin permiso no hay enlace, y escribir la dirección no abre la lista', async ({ page }) => {
    await abrir(page, 'TABLERO_FINANCIERO_VER', '/tablero/financiero', { '/indicadores': { cuerpo: FINANCIERO } })
    await expect(tarjeta(page).getByText('184.500,00').first()).toBeVisible()
    await expect(page.locator('[data-indicador]').getByRole('link')).toHaveCount(0)
    await navegarSinRecargar(page, '/operacion/recargas')
    await expect(page).toHaveURL(/\/tablero$/)
  })
})

test('acceso: la tarjeta del tablero financiero lleva a su ruta real (no a %2F)', async ({ page }) => {
  await abrir(page, 'TABLERO_FINANCIERO_VER', '/tablero', { '/indicadores': { cuerpo: FINANCIERO } })
  await page.locator('[data-tutorial-id="tablero-tablero/financiero"]').click()
  await expect(page).toHaveURL(/\/tablero\/financiero$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Tablero financiero' })).toBeVisible()
})
