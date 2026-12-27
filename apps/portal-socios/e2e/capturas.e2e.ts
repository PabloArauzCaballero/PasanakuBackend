import { expect, test, type Page } from '@playwright/test'
import path from 'node:path'
import { billetera, desafio, evidencia, retiro } from '../pruebas/doble/nucleo'
import { aMedida, importacion } from '../pruebas/doble/publicidad'
import { esperarAnimaciones, esperarVista, json, prepararPortal, type Nivel } from './apoyo/doble'

/**
 * Prueba visual (regla 95.7 / visual-proof) — «backend simulado». Doce vistas × tres viewports × dos temas × tres
 * niveles (datos, vacío, error/501), más los estados que no se ven al entrar (cajón de producto, revisión de la
 * importación, paso del código del retiro, menú del teléfono). Las capturas van FUERA del repo
 * (`.playwright/portal-socios-capturas`, artifact de CI): `scripts/ci/sin_capturas.sh` rechaza imágenes versionadas.
 * Tomarlas no alcanza: se MIRAN (hojas de contacto) y lo visto se registra en el REPORTE.
 */
const DIR = process.env['CAPTURAS_DIR'] ?? path.resolve(__dirname, '../../../.playwright/portal-socios-capturas')
const VIEWPORTS = { movil: { width: 360, height: 800 }, tablet: { width: 768, height: 1024 }, escritorio: { width: 1280, height: 800 } } as const
const TEMAS = ['claro', 'oscuro'] as const
const VISTAS: [string, string][] = [
  ['analitica', 'Analítica y sentimiento'], ['productos', 'Productos'], ['importar', 'Importar catálogo'], ['ventas', 'Ventas'],
  ['billetera', 'Billetera'], ['retirar', 'Retirar'], ['resenas', 'Reseñas'], ['sugerencias', 'Sugerencias'],
  ['perfil', 'Perfil del negocio'], ['usuarios', 'Usuarios'],
  ['sucursales', 'Sucursales'], ['chats', 'Chats con clientes'],
]

async function cadaCombinacion(page: Page, nombre: string, ir: () => Promise<void>): Promise<void> {
  for (const [vp, tamano] of Object.entries(VIEWPORTS)) {
    for (const tema of TEMAS) {
      await page.setViewportSize(tamano)
      await page.emulateMedia({ colorScheme: tema === 'claro' ? 'light' : 'dark' })
      await ir()
      await esperarAnimaciones(page)
      await page.screenshot({ path: path.join(DIR, `${nombre}--${vp}--${tema}.png`), fullPage: true })
      // Sin desplazamiento horizontal de la página en ningún viewport (80.6 / 95.4.4).
      const sobra = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
      expect.soft(sobra, `${nombre} en ${vp} (${tema}) desborda ${sobra} px a lo ancho`).toBeLessThanOrEqual(0)
    }
  }
}

test.describe('capturas · backend simulado', () => {
  for (const nivel of ['datos', 'vacio', 'error'] as Nivel[]) {
    for (const [ruta, titulo] of VISTAS) {
      test(`${ruta} · ${nivel}`, async ({ page }) => {
        const vigia = await prepararPortal(page, { nivel })
        await cadaCombinacion(page, `${ruta}--${nivel}`, async () => {
          await page.goto(`/${ruta}`)
          await esperarVista(page, titulo)
        })
        vigia.verificar()
      })
    }
  }

  // Quien entró y no representa a ningún negocio, o todavía no tiene un rol: dice a quién pedirle el acceso.
  test('sin acceso a un negocio', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.route('**/api/v1/socios/mios', (r) => json(r, { items: [] }))
    await cadaCombinacion(page, 'sin-negocio', async () => {
      await page.goto('/ventas')
      await expect(page.getByText('Todavía no tenés acceso a ningún negocio.')).toBeVisible()
    })
    vigia.verificar()
  })

  // CU-150: quien tiene sucursales asignadas lee que los números son solo de esas.
  test('analítica de quien atiende una sucursal', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.route('**/api/v1/socios/mios', (r) => json(r, aMedida(['ANALITICA_VER'], ['00000000-0000-4000-8000-0000000000f1'])))
    await cadaCombinacion(page, 'analitica-por-sucursal', async () => {
      await page.goto('/analitica')
      await esperarVista(page, 'Analítica y sentimiento')
      await expect(page.getByText('Estos números cuentan solo las compras de las sucursales que tenés asignadas.')).toBeVisible()
    })
    vigia.verificar()
  })

  // Nivel extremo (R0-637 H1–H3): título de 120 caracteres sin espacios, semanas sin reseñas y listas de 50 con cursor.
  for (const [ruta, titulo] of VISTAS.filter(([r]) => ['analitica', 'productos', 'ventas', 'billetera'].includes(r))) {
    test(`${ruta} · extremo`, async ({ page }) => {
      const vigia = await prepararPortal(page, { nivel: 'extremo' })
      await cadaCombinacion(page, `${ruta}--extremo`, async () => {
        await page.goto(`/${ruta}`)
        await esperarVista(page, titulo)
      })
      vigia.verificar()
    })
  }

  test('estados internos de la tienda: entrega, sucursal, fotos y conversación', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await cadaCombinacion(page, 'ventas-entrega--datos', async () => {
      await page.goto('/ventas')
      await esperarVista(page, 'Ventas')
      await page.getByRole('button', { name: /^Confirmar entrega de/ }).click()
      await page.getByRole('dialog').getByRole('button', { name: 'Confirmar entrega' }).click()
      await page.getByText('Escribí los 8 dígitos').waitFor()
    })
    await cadaCombinacion(page, 'sucursales-cajon--datos', async () => {
      await page.goto('/sucursales')
      await esperarVista(page, 'Sucursales')
      await page.getByRole('button', { name: 'Editar Centro' }).click()
      await page.getByRole('dialog', { name: 'Editar sucursal' }).waitFor()
    })
    await cadaCombinacion(page, 'productos-fotos--datos', async () => {
      await page.goto('/productos')
      await esperarVista(page, 'Productos')
      await page.getByRole('button', { name: /^Fotos de Juego/ }).click()
      await page.getByRole('img', { name: 'De costado' }).waitFor()
    })
    await cadaCombinacion(page, 'chats-conversacion--datos', async () => {
      await page.goto('/chats')
      await esperarVista(page, 'Chats con clientes')
      await page.getByText('Ana R.').first().click()
      await page.getByText('Perfecto, paso mañana').last().waitFor()
    })
    vigia.verificar()
  })

  test('ya hay un retiro igual: se pregunta antes de pedir otro', async ({ page }) => {
    const vigia = await prepararPortal(page)
    vigia.esperar(422)
    await page.route('**/api/v1/sesiones/desafios', (r) => json(r, desafio, 201))
    await page.route('**/api/v1/sesiones/desafios/*/verificacion', (r) => json(r, evidencia))
    await page.route(/\/billeteras-de-socio\/[^/]+\/retiros$/, (r) => json(r, { codigo: 'AP-CU11-25', mensaje: 'x', trazaId: 't', detalle: { ordenRetiroId: 'x', estado: 'EN_PROCESO', pedidoEn: '2026-12-01T15:00:00Z' } }, 422))
    await cadaCombinacion(page, 'retirar-igual--datos', async () => {
      await page.goto('/retirar')
      await esperarVista(page, 'Retirar')
      await page.getByLabel('Monto a retirar').fill('500,00')
      await page.getByRole('button', { name: 'Continuar' }).click()
      await page.getByLabel(/Código de 6 dígitos/).first().fill('123456')
      await expect(page.getByRole('heading', { name: '¿Es otro retiro?' })).toBeVisible()
    })
    vigia.verificar()
  })

  test('un retiro en duda: al salir o recargar no se puede empezar otro', async ({ page }) => {
    const vigia = await prepararPortal(page)
    vigia.esperar(503)
    await page.route('**/api/v1/sesiones/desafios', (r) => json(r, desafio, 201))
    await page.route('**/api/v1/sesiones/desafios/*/verificacion', (r) => json(r, evidencia))
    await page.route(/\/billeteras-de-socio\/[^/]+\/retiros$/, (r) => json(r, { codigo: 'AP-CU00-04', mensaje: 'x', trazaId: 't' }, 503))
    await cadaCombinacion(page, 'retirar-en-duda--datos', async () => {
      await page.evaluate(() => sessionStorage.clear()).catch(() => undefined)
      await page.goto('/retirar')
      await esperarVista(page, 'Retirar')
      await page.getByLabel('Monto a retirar').fill('500,00')
      await page.getByRole('button', { name: 'Continuar' }).click()
      await page.getByLabel(/Código de 6 dígitos/).first().fill('123456')
      await expect(page.getByText('no se retira dos veces')).toBeVisible()
      await page.getByRole('link', { name: 'Ver la billetera y los retiros' }).click()
      await esperarVista(page, 'Billetera')
      await page.goto('/retirar') // recargar tampoco la pierde
      await expect(page.getByText('Todavía no sabemos si tu retiro anterior se hizo')).toBeVisible()
      await expect(page.getByLabel('Monto a retirar')).toHaveCount(0)
    })
    vigia.verificar()
  })

  test('invitación, y retiro confirmado con el saldo vuelto a leer', async ({ page }) => {
    const vigia = await prepararPortal(page)
    let retirado = false
    await page.route('**/api/v1/sesiones/desafios', (r) => json(r, desafio, 201))
    await page.route('**/api/v1/sesiones/desafios/*/verificacion', (r) => json(r, evidencia))
    await page.route(/\/billeteras-de-socio\/[^/]+\/retiros$/, (r) => ((retirado = true), json(r, retiro, 201)))
    await page.route(/\/billeteras-de-socio\/[^/?]+$/, (r) => json(r, retirado ? { ...billetera.ok, disponible: { monto: '1340.50', moneda: 'BOB' } } : billetera.ok))
    await cadaCombinacion(page, 'retirar-listo--datos', async () => {
      retirado = false
      await page.goto('/retirar')
      await esperarVista(page, 'Retirar')
      await page.getByLabel('Monto a retirar').fill('500,00')
      await page.getByRole('button', { name: 'Continuar' }).click()
      await page.getByLabel(/Código de 6 dígitos/).first().fill('123456')
      await expect(page.getByText('Pedimos tu retiro')).toBeVisible()
      await expect(page.getByText(/1\.?340,50/)).toBeVisible()
      await expect(page.getByText(/1\.?840,50/)).toHaveCount(0)
    })
    await page.route('**/api/v1/sesion/refrescar', (r) => json(r, { codigo: 'AP-CU04-00', mensaje: 'sin sesión', trazaId: 't' }, 401))
    vigia.esperar(401)
    await page.route('**/api/v1/cuenta/invitacion/consultar', (r) => json(r, { alcance: 'INVITACION_SOCIO', nombres: 'Persona', venceEn: '2026-12-08T00:00:00Z', requiereClaveActual: false, requiereFactor: true }))
    await cadaCombinacion(page, 'invitacion--datos', async () => {
      await page.goto('/ingreso')
      await page.goto('/invitacion#token=tok-ejemplo')
      await expect(page.getByRole('button', { name: 'Generar mi código QR' })).toBeVisible()
    })
    vigia.verificar()
  })

  test('estados internos: cajón de producto, revisión de importación, código de retiro y menú del teléfono', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.route(/\/importaciones$/, (r) => json(r, importacion.conErrores, 201))
    await page.route('**/api/v1/sesiones/desafios', (r) => json(r, desafio, 201))
    await cadaCombinacion(page, 'productos-cajon--datos', async () => {
      await page.goto('/productos')
      await esperarVista(page, 'Productos')
      await page.getByRole('button', { name: 'Nuevo producto' }).click()
      await page.getByRole('dialog', { name: 'Nuevo producto' }).getByRole('button', { name: 'Crear producto' }).click()
    })
    await cadaCombinacion(page, 'importar-revision--datos', async () => {
      await page.goto('/importar')
      await esperarVista(page, 'Importar catálogo')
      await page.getByLabel('Planilla de productos').setInputFiles({ name: 'productos.csv', mimeType: 'text/csv', buffer: Buffer.from('titulo,precio\nTaza,35.00\n') })
      await page.getByLabel('Imágenes en ZIP').setInputFiles({ name: 'fotos.zip', mimeType: 'application/zip', buffer: Buffer.from('PK') })
      await page.getByRole('button', { name: 'Validar planilla' }).click()
      await page.getByText('Hay 1 fila con errores').waitFor()
    })
    await cadaCombinacion(page, 'retirar-codigo--datos', async () => {
      await page.goto('/retirar')
      await esperarVista(page, 'Retirar')
      await page.getByLabel('Monto a retirar').fill('500,00')
      await page.getByRole('button', { name: 'Continuar' }).click()
      await page.getByRole('heading', { name: 'Confirmá con tu código' }).waitFor()
    })
    for (const tema of TEMAS) {
      await page.setViewportSize(VIEWPORTS.movil)
      await page.emulateMedia({ colorScheme: tema === 'claro' ? 'light' : 'dark' })
      await page.goto('/analitica')
      await esperarVista(page, 'Analítica y sentimiento')
      await page.getByRole('button', { name: /menú/i }).first().click()
      await page.getByRole('dialog').waitFor()
      await esperarAnimaciones(page)
      await page.screenshot({ path: path.join(DIR, `menu-abierto--datos--movil--${tema}.png`) })
    }
    vigia.verificar()
  })
})
