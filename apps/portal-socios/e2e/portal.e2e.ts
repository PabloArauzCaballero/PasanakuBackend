import { expect, test } from '@playwright/test'
import { billetera, desafio, evidencia, retiro } from '../pruebas/doble/nucleo'
import { importacion, importacionConfirmada, productoCreado } from '../pruebas/doble/publicidad'
import { esperarVista, json, prepararPortal } from './apoyo/doble'

/**
 * Recorridos del portal del socio — «backend simulado» (doble declarado sobre el simulado; NO integración real).
 * Cada prueba vigila consola y red: un error inesperado la hace fallar.
 */
test.describe('portal del socio · backend simulado', () => {
  test('analítica: llega como vista inicial, con tarjetas, gráficos y su tabla alternativa', async ({ page }) => {
    const vigia = await prepararPortal(page, { rol: 'ATENCION' })
    await page.goto('/')
    await expect(page).toHaveURL(/\/analitica$/)
    await esperarVista(page, 'Analítica y sentimiento')
    await expect(page.getByRole('group', { name: 'Calificación del negocio' })).toContainText('4,3 de 5')
    const tendencia = page.getByRole('region', { name: 'Tendencia semanal' })
    await expect(tendencia.getByRole('img')).toHaveAttribute('aria-label', /Promedio semanal/)
    await tendencia.getByRole('button', { name: /Ver como tabla/ }).click()
    await expect(tendencia.getByRole('table')).toBeVisible()
    await expect(tendencia.getByRole('row')).toHaveCount(7)
    vigia.verificar()
  })

  test('roles: VENTAS no ve Usuarios ni Retirar; ATENCIÓN no ve Productos ni Billetera; no hay «Inicio»', async ({ page }) => {
    const vigia = await prepararPortal(page, { rol: 'VENTAS' })
    await page.goto('/productos')
    await esperarVista(page, 'Productos')
    const menu = page.getByRole('navigation').first()
    await expect(menu.getByRole('link', { name: 'Productos' })).toBeVisible()
    await expect(menu.getByRole('link', { name: 'Usuarios' })).toHaveCount(0)
    await expect(menu.getByRole('link', { name: 'Retirar' })).toHaveCount(0)
    await expect(menu.getByRole('link', { name: 'Inicio' })).toHaveCount(0)
    vigia.verificar()
    await page.unrouteAll({ behavior: 'ignoreErrors' })
    const vigia2 = await prepararPortal(page, { rol: 'ATENCION' })
    await page.goto('/billetera')
    await expect(page).not.toHaveURL(/\/billetera$/)
    await expect(menu.getByRole('link', { name: 'Billetera' })).toHaveCount(0)
    await expect(menu.getByRole('link', { name: 'Productos' })).toHaveCount(0)
    await expect(menu.getByRole('link', { name: 'Reseñas' })).toBeVisible()
    vigia2.verificar()
  })

  test('invitación: enlace → código QR → código de 6 dígitos y clave → cuenta activa', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.route('**/api/v1/sesion/refrescar', (r) => json(r, { codigo: 'AP-CU04-00', mensaje: 'sin sesión', trazaId: 't' }, 401))
    vigia.esperar(401)
    await page.route('**/api/v1/cuenta/invitacion/consultar', (r) => json(r, { alcance: 'INVITACION_SOCIO', nombres: 'Persona', venceEn: '2026-12-08T00:00:00Z', requiereClaveActual: false, requiereFactor: true }))
    await page.route('**/api/v1/cuenta/invitacion/factor', (r) => json(r, { factorId: '77770000-0000-4000-8000-000000000001', semilla: 'SEMILLASINTETICA', uriOtpauth: 'otpauth://totp/AportaYa:sintetico?secret=SEMILLASINTETICA' }))
    let completar: unknown = null
    await page.route('**/api/v1/cuenta/invitacion/completar', (r) => {
      completar = r.request().postDataJSON()
      return json(r, { alcance: 'INVITACION_SOCIO', sesionesCerradas: 0 })
    })
    await page.goto('/invitacion#token=tok-sintetico-e2e')
    await expect(page).not.toHaveURL(/token=/)
    await page.getByRole('button', { name: 'Generar mi código QR' }).click()
    await expect(page.getByRole('img', { name: /Código QR/ })).toBeVisible()
    await page.getByLabel('Código de 6 dígitos de tu aplicación').first().fill('123456')
    await page.getByLabel('Clave nueva').fill('una-clave-larga-sintetica-2026')
    await page.getByLabel('Repetí la clave').fill('una-clave-larga-sintetica-2026')
    await page.getByRole('button', { name: 'Activar mi acceso' }).click()
    await expect(page.getByRole('button', { name: 'Ir al ingreso' })).toBeVisible()
    expect(completar).toMatchObject({ token: 'tok-sintetico-e2e', claveNueva: 'una-clave-larga-sintetica-2026' })
    vigia.verificar()
  })

  test('productos: alta en el cajón con precio como cadena decimal, y publicar con una sola petición', async ({ page }) => {
    const vigia = await prepararPortal(page)
    const altas: unknown[] = []
    await page.route(/\/api\/v1\/socios\/[^/]+\/productos$/, async (r) => (r.request().method() === 'POST' ? (altas.push(r.request().postDataJSON()), json(r, productoCreado, 201)) : r.fallback()))
    let cambios = 0
    await page.route(/\/productos\/[^/]+\/estado$/, async (r) => {
      cambios++
      await new Promise((ok) => setTimeout(ok, 300))
      return json(r, { ...productoCreado, estado: 'PUBLICADA', estadoModeracion: 'APROBADA' })
    })
    await page.goto('/productos')
    await esperarVista(page, 'Productos')
    await page.getByRole('button', { name: 'Nuevo producto' }).click()
    const cajon = page.getByRole('dialog', { name: 'Nuevo producto' })
    await cajon.getByLabel('Título').fill('Licuadora de 600 W')
    await cajon.getByLabel('Precio').fill('389,90')
    await cajon.getByLabel('Categoría').selectOption('HOGAR')
    await cajon.getByRole('button', { name: 'Crear producto' }).click()
    await expect(page.getByText('Creamos «Licuadora de 600 W»')).toBeVisible()
    expect(altas).toEqual([{ titulo: 'Licuadora de 600 W', texto: null, precio: '389.90', stock: null, entregaEstimadaDias: 3, categoria: 'HOGAR' }])
    const publicar = page.getByRole('button', { name: /^Publicar Licuadora/ })
    await publicar.dblclick()
    await expect(page.getByText('ya está a la venta')).toBeVisible()
    expect(cambios).toBe(1)
    vigia.verificar()
  })

  test('importación: planilla → vista previa por celda → confirmar crea los borradores', async ({ page }) => {
    const vigia = await prepararPortal(page)
    let cargas = 0
    await page.route(/\/importaciones$/, (r) => (cargas++, json(r, cargas === 1 ? importacion.conErrores : importacion.lista, 201)))
    await page.route(/\/importaciones\/[^/]+\/descarte$/, (r) => json(r, { ...importacion.conErrores, estado: 'DESCARTADA' }))
    await page.route(/\/importaciones\/[^/]+\/confirmacion$/, (r) => json(r, importacionConfirmada))
    await page.goto('/importar')
    await esperarVista(page, 'Importar catálogo')
    const planilla = { name: 'productos.csv', mimeType: 'text/csv', buffer: Buffer.from('titulo,precio,categoria,entregaEstimadaDias\nTaza,35.00,HOGAR,3\n') }
    await page.getByLabel('Planilla de productos').setInputFiles(planilla)
    await page.getByRole('button', { name: 'Validar planilla' }).click()
    await expect(page.getByText('Escribilo con dos decimales, como 120.50.')).toBeVisible()
    await page.getByRole('button', { name: 'Descartar y cargar otra' }).click()
    await expect(page.getByText('No se creó ningún producto')).toBeVisible()
    await page.getByLabel('Planilla de productos').setInputFiles(planilla)
    await page.getByRole('button', { name: 'Validar planilla' }).click()
    await page.getByRole('button', { name: 'Crear 2 productos' }).first().click()
    await page.getByRole('dialog').getByRole('button', { name: 'Crear 2 productos' }).click()
    await expect(page.getByRole('heading', { name: '2 productos creados como borradores' })).toBeVisible()
    vigia.verificar()
  })

  test('billetera: Disponible / Por liberar / En retiro desde el doble, con «Procesando»', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.goto('/billetera')
    await esperarVista(page, 'Billetera')
    for (const k of ['Disponible', 'Por liberar', 'En retiro']) await expect(page.getByRole('group', { name: k })).toBeVisible()
    await expect(page.getByText('Procesando').first()).toBeVisible()
    vigia.verificar()
  })

  test('retiro con segundo factor: desafío atado al monto, código, y UN solo retiro aunque se insista', async ({ page }) => {
    const vigia = await prepararPortal(page)
    const desafios: unknown[] = []
    const pedidos: { cuerpo: unknown; clave: string | null }[] = []
    await page.route('**/api/v1/sesiones/desafios', (r) => (desafios.push(r.request().postDataJSON()), json(r, desafio, 201)))
    await page.route(/\/sesiones\/desafios\/[^/]+\/verificacion$/, (r) => json(r, evidencia))
    await page.route(/\/billeteras-de-socio\/[^/]+\/retiros$/, async (r) => {
      if (r.request().method() !== 'POST') return r.fallback()
      pedidos.push({ cuerpo: r.request().postDataJSON(), clave: r.request().headers()['idempotency-key'] ?? null })
      await new Promise((ok) => setTimeout(ok, 400))
      return json(r, retiro, 201)
    })
    await page.goto('/retirar')
    await esperarVista(page, 'Retirar')
    await expect(page.getByRole('group', { name: 'Disponible para retirar' })).toBeVisible()
    await page.getByLabel('Monto a retirar').fill('500,00')
    await page.getByRole('button', { name: 'Continuar' }).click()
    // Completar los 6 dígitos ya envía (como en el teléfono): insistir con el botón mientras viaja no repite nada.
    await page.getByLabel(/Código de 6 dígitos/).first().fill('123456')
    const retirando = page.getByRole('button', { name: 'Retirando…' })
    await expect(retirando).toBeDisabled()
    await retirando.click({ force: true, timeout: 1000 }).catch(() => undefined)
    await page.keyboard.press('Enter')
    await expect(page.getByRole('heading', { name: 'Pedimos tu retiro' })).toBeVisible()
    expect(desafios).toEqual([{ proposito: 'RETIRO', monto: '500.00', moneda: 'BOB' }])
    expect(pedidos).toHaveLength(1)
    expect(pedidos[0]!.cuerpo).toEqual({ monto: { monto: '500.00', moneda: 'BOB' }, evidenciaMfa: evidencia.evidencia })
    expect(pedidos[0]!.clave).toBeTruthy()
    expect(billetera.ok.retirosHabilitados).toBe(true)
    vigia.verificar()
  })
})
