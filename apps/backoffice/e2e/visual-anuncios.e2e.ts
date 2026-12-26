import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * CU-183 · anuncios: lista, armado con vista previa y ficha con resultados, en 3 viewports × 2 temas, con desborde y
 * contraste medidos por `capturar`. **Las respuestas son un DOBLE DECLARADO** con la forma de `publicidad.yaml`; permisos y
 * persistencia los prueban `AnunciosWebTest` y `CU183AnuncioTest`. Datos sintéticos; la imagen es un dibujo hecho acá.
 */
const ID = 'a1870000-0000-4000-8000-0000000000aa'
const DIBUJO = '<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="600"><rect width="1200" height="600" fill="#1f6f5c"/><circle cx="900" cy="300" r="180" fill="#f2b84b"/><text x="90" y="330" font-size="96" fill="#fff" font-family="sans-serif">2 x 1</text></svg>'
const medido = { medicion: 'CON_DATOS', vistas: 12500, personas: 4300, admiteToques: true, toques: 500, porcentajeDeToques: '4.00', gastado: '250.0000' }
const nada = { medicion: 'SIN_MEDICION', vistas: 0, personas: 0, admiteToques: true, toques: 0, porcentajeDeToques: null, gastado: '0.0000' }
const bob = (monto: string) => ({ monto, moneda: 'BOB' })
const anuncio = (p: object = {}) => ({
  campanaId: ID, cuentaPublicitariaId: 'cp-1', sinAutor: false, pausadoPorLaPlataforma: false, publico: 'TODAS', nombre: 'Semana del dos por uno', anunciante: 'Panadería La Espiga SRL', piezaCreativaId: 'p-1', titulo: 'Llevate dos panes por uno', texto: 'Solo esta semana, en la tienda de aliados.', lugar: 'INICIO', nombreDelLugar: 'Pantalla de inicio', nombreDelPublico: 'Todas las personas',
  estado: 'ACTIVA', fechaInicio: '2026-12-26T04:00:00Z', fechaFin: '2027-01-10T04:00:00Z', presupuestoTotal: bob('500.00'), presupuestoDiario: bob('50.00'), cobro: 'POR_MIL_VISTAS', precio: bob('20.00'), topePorPersonaDia: 3, desempeno: medido, ...p,
})
const imagen = (p: object = {}) => ({ piezaCreativaId: 'p-1', titulo: 'Llevate dos panes por uno', texto: 'Solo esta semana, en la tienda de aliados.', estadoModeracion: 'APROBADA', motivo: null, creadaEn: '2026-12-25T12:00:00Z', ...p })
const IMAGENES = [imagen(), imagen({ piezaCreativaId: 'p-2', titulo: 'Facturas frescas', texto: null, estadoModeracion: 'PENDIENTE' }), imagen({ piezaCreativaId: 'p-3', titulo: 'Oferta vieja', texto: null, estadoModeracion: 'RECHAZADA', motivo: 'El texto de la imagen no se lee.' })]

type Doble = { lista?: object[]; uno?: object; cae?: boolean }

async function abrir(page: Page, permisos: string[], ruta: string, doble: Doble = {}): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') errores.push(m.text()) })
  page.on('pageerror', (e) => errores.push(e.message))
  await page.route((u) => u.pathname.includes('/api/v1/publicidad/anunciantes'), (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ items: [{ anuncianteId: 'a-1', tipo: 'SOCIO_COMERCIAL', razonSocialFacturacion: 'Panadería La Espiga SRL', estado: 'ACTIVO', creadoEn: '2026-12-01T12:00:00Z', cuentaPublicitariaId: 'cp-1', estadoCuenta: 'ACTIVA', limiteGastoMensual: bob('900.00') }] }) }))
  await page.route((u) => u.pathname.includes('/api/v1/anuncios'), (r) => {
    const camino = new URL(r.request().url()).pathname.split('/anuncios')[1] ?? ''
    if (camino.endsWith('/contenido')) return r.fulfill({ status: 200, contentType: 'image/svg+xml', body: DIBUJO })
    if (doble.cae) return r.fulfill({ status: 403, contentType: 'application/json', body: '{}' })
    const cuerpo =
      camino === '/campanas' ? { items: doble.lista ?? [] }
      : camino === '/lugares' ? { items: [
          { codigo: 'INICIO', nombre: 'Pantalla de inicio', descripcion: 'Una tarjeta debajo del resumen, al abrir la app.', capacidad: 3, ocupados: 1 },
          { codigo: 'GRUPOS', nombre: 'Lista de grupos', descripcion: 'Una tarjeta entre los grupos para sumarse.', capacidad: 5, ocupados: 5 },
        ] }
      : camino === '/publicos' ? { items: [{ codigo: 'TODAS', nombre: 'Todas las personas' }, { codigo: 'ANDROID', nombre: 'Quienes usan un teléfono Android' }, { codigo: 'IPHONE', nombre: 'Quienes usan un iPhone' }] }
      : camino === '/imagenes' ? { items: IMAGENES }
      : (doble.uno ?? anuncio())
    return r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  })
  await abrirSesionDePruebaYNavegar(page, ['ver:publicidad', ...permisos], 'oficial', ruta)
  return errores
}

async function recorrer(page: Page, nombre: string): Promise<void> {
  for (const viewport of Object.keys(VIEWPORTS) as Viewport[]) for (const tema of TEMAS) await capturar(page, 'anuncios', nombre, viewport, tema)
}

test('lista: cada anuncio con su resultado, y el que nadie vio lo dice', async ({ page }) => {
  const errores = await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], '/publicidad/anuncios', { lista: [anuncio(), anuncio({ campanaId: ID.replace(/a$/, 'b'), nombre: 'Facturas frescas', estado: 'EN_REVISION', desempeno: nada })] })
  await expect(page.getByRole('link', { name: 'Semana del dos por uno' })).toBeVisible()
  await expect(page.getByText('Sin medición')).toBeVisible()
  await recorrer(page, 'lista')
  expect(errores, 'consola sin errores').toEqual([])
})

test('lista vacía y lista con error', async ({ page }) => {
  await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], '/publicidad/anuncios')
  await expect(page.getByText('Todavía no hay anuncios.')).toBeVisible()
  await recorrer(page, 'vacia')
})

test('lista con error: se dice y se puede reintentar', async ({ page }) => {
  await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], '/publicidad/anuncios', { cae: true })
  await expect(page.getByRole('button', { name: 'Volver a intentar' }).first()).toBeVisible()
  await recorrer(page, 'error')
})

test('armar: sin identificadores, con la imagen a la vista y el aviso de lugar lleno', async ({ page }) => {
  const errores = await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], '/publicidad/anuncios/nuevo')
  await page.getByLabel('Quién anuncia').selectOption({ label: 'Panadería La Espiga SRL' })
  await page.getByText('Solo esta semana, en la tienda de aliados.').first().click()
  await page.getByLabel('Nombre para encontrarlo').fill('Semana del dos por uno')
  await page.getByText('Lista de grupos').click()
  await expect(page.getByText('Ese lugar ya tiene todos sus anuncios')).toBeVisible()
  await expect(page.getByRole('img', { name: 'Llevate dos panes por uno' })).toBeVisible()
  await recorrer(page, 'editor')
  await page.getByText('Paga solo cuando alguien lo toca').click()
  await expect(page.getByText('ese toque no se cobra')).toBeVisible()
  await recorrer(page, 'editor-por-toque')
  await page.getByRole('button', { name: 'Subir una imagen' }).click()
  await expect(page.getByRole('dialog').getByText('La revisa otra persona.')).toBeVisible()
  await recorrer(page, 'subir')
  expect(errores, 'consola sin errores').toEqual([])
})

test('ficha: resultados con su definición', async ({ page }) => {
  const errores = await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], `/publicidad/anuncios/${ID}`)
  await expect(page.getByText('4,00 %')).toBeVisible()
  await expect(page.getByRole('img', { name: 'Llevate dos panes por uno' })).toBeVisible()
  await recorrer(page, 'ficha')
  expect(errores, 'consola sin errores').toEqual([])
})

test('quien solo aprueba decide y no llega al armado', async ({ page }) => {
  await abrir(page, ['PUBLICIDAD_APROBAR_CAMPANA'], `/publicidad/anuncios/${ID}`, { uno: anuncio({ estado: 'EN_REVISION', desempeno: nada }) })
  await page.getByRole('button', { name: 'No aprobar' }).click()
  await expect(page.getByRole('dialog').getByLabel('Por qué no')).toBeVisible()
  await recorrer(page, 'rechazar')
  await page.goto('/publicidad/anuncios/nuevo')
  await expect(page).not.toHaveURL(/anuncios\/nuevo/)
})

test('ficha: aprobado pero sin lugar, no dice que está saliendo', async ({ page }) => {
  const errores = await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], `/publicidad/anuncios/${ID}`, { uno: anuncio({ noSalePor: 'SIN_LUGAR', desempeno: nada }) })
  await expect(page.getByText('Espera lugar')).toBeVisible()
  await expect(page.getByText('Saliendo')).toHaveCount(0)
  await recorrer(page, 'espera-lugar')
  expect(errores, 'consola sin errores').toEqual([])
})

test('en pausa: dice si lo pausó la plataforma o quien anuncia', async ({ page }) => {
  for (const [nombre, laPlataforma, dice] of [['pausa-plataforma', true, 'Lo puso en pausa la plataforma'], ['pausa-anunciante', false, 'Lo puso en pausa quien anuncia']] as const) {
    const errores = await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], `/publicidad/anuncios/${ID}`, { uno: anuncio({ estado: 'PAUSADA', pausadoPorLaPlataforma: laPlataforma }) })
    await expect(page.getByText(dice)).toBeVisible()
    await recorrer(page, nombre)
    expect(errores, 'consola sin errores').toEqual([])
  }
})

test('sin autor registrado: explica por qué no vuelve a salir, y duplicarlo trae lo que tenía', async ({ page }) => {
  const errores = await abrir(page, ['PUBLICIDAD_ANUNCIANTES'], `/publicidad/anuncios/${ID}`, { uno: anuncio({ estado: 'PAUSADA', sinAutor: true }) })
  await expect(page.getByText('No quedó registrado quién lo creó')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Volver a mostrarlo' })).toHaveCount(0)
  await recorrer(page, 'sin-autor')
  await page.getByRole('button', { name: 'Duplicar' }).click()
  await expect(page.getByText('Copiamos lo que tenía el original')).toBeVisible()
  await expect(page.getByLabel('Nombre para encontrarlo')).toHaveValue('Semana del dos por uno')
  await expect(page.getByRole('img', { name: 'Llevate dos panes por uno' })).toBeVisible()
  await recorrer(page, 'copia')
  expect(errores, 'consola sin errores').toEqual([])
})
