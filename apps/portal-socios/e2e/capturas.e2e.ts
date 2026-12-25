import { expect, test, type Page } from '@playwright/test'
import path from 'node:path'
import { desafio } from '../pruebas/doble/nucleo'
import { importacion } from '../pruebas/doble/publicidad'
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

  test('usuarios: invitar con permisos a medida y en algunas sucursales, y cambiar el acceso', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await cadaCombinacion(page, 'usuarios-invitar--datos', async () => {
      await page.goto('/usuarios')
      await esperarVista(page, 'Usuarios')
      await page.getByRole('button', { name: 'Invitar persona' }).click()
      const cajon = page.getByRole('dialog', { name: 'Invitar a una persona' })
      await cajon.getByRole('radio', { name: /medida/i }).check()
      await cajon.getByRole('checkbox', { name: 'Crear y editar productos' }).check()
      await expect(cajon.getByRole('checkbox', { name: 'Ver los productos' })).toBeChecked()
      await cajon.getByRole('radio', { name: /algunas/i }).check()
      await cajon.getByRole('checkbox', { name: 'Centro' }).check()
    })
    await cadaCombinacion(page, 'usuarios-acceso--datos', async () => {
      await page.goto('/usuarios')
      await esperarVista(page, 'Usuarios')
      await page.getByRole('button', { name: 'Cambiar acceso de Persona Sintética B' }).click()
      await page.getByRole('dialog').getByRole('radio', { name: /Atención/ }).check()
    })
    vigia.verificar()
  })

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
