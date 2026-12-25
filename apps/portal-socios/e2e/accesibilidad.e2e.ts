import { expect, test, type Page } from '@playwright/test'
import path from 'node:path'
import { desafio, evidencia, retiro } from '../pruebas/doble/nucleo'
import { productos } from '../pruebas/doble/publicidad'
import { esperarAnimaciones, esperarVista, json, prepararPortal } from './apoyo/doble'

/**
 * Accesibilidad — «backend simulado». axe-core inyectado (mismo criterio que el backoffice: sin dependencia nueva) en
 * cada vista, en claro y en oscuro: cero violaciones serias o críticas. Y los dos recorridos que el lote exige hacer
 * solo con teclado: Productos y Retirar. Lo automático no alcanza (80.7.3): por eso el teclado se prueba aparte.
 */
const AXE = path.resolve(__dirname, '../../../node_modules/axe-core/axe.min.js')
const VISTAS: [string, string][] = [
  ['/analitica', 'Analítica y sentimiento'], ['/productos', 'Productos'], ['/importar', 'Importar catálogo'], ['/ventas', 'Ventas'],
  ['/billetera', 'Billetera'], ['/retirar', 'Retirar'], ['/resenas', 'Reseñas'], ['/sugerencias', 'Sugerencias'],
  ['/perfil', 'Perfil del negocio'], ['/usuarios', 'Usuarios'], ['/sucursales', 'Sucursales'], ['/chats', 'Chats con clientes'],
]

async function axe(page: Page): Promise<string[]> {
  await page.addScriptTag({ path: AXE })
  const r = await page.evaluate(async () => {
    // @ts-expect-error inyectado por addScriptTag
    const res = await window.axe.run(document, { resultTypes: ['violations'] })
    return (res.violations as { id: string; impact: string; nodes: { target: string[] }[] }[]).filter((v) => v.impact === 'serious' || v.impact === 'critical').map((v) => `${v.id} (${v.impact}) en ${v.nodes.map((n) => n.target.join(' ')).slice(0, 3).join(' | ')}`)
  })
  return r
}

/** Tab hasta que el foco cumpla la condición (máximo `tope` pasos). Devuelve si llegó. */
async function tabHasta(page: Page, condicion: () => boolean, tope = 80): Promise<boolean> {
  for (let i = 0; i < tope; i++) {
    await page.keyboard.press('Tab')
    if (await page.evaluate(condicion)) return true
  }
  return false
}

test.describe('accesibilidad · backend simulado', () => {
  for (const tema of ['light', 'dark'] as const) {
    test(`axe en las doce vistas y el acceso (${tema === 'light' ? 'claro' : 'oscuro'}): 0 serias o críticas`, async ({ page }) => {
      await page.emulateMedia({ colorScheme: tema })
      const vigia = await prepararPortal(page)
      const halladas: string[] = []
      for (const [ruta, titulo] of VISTAS) {
        await page.goto(ruta)
        await esperarVista(page, titulo)
        halladas.push(...(await axe(page)).map((v) => `${ruta}: ${v}`))
      }
      // Los estados que no se ven al entrar: la entrega, el cajón de sucursal, las fotos y una conversación abierta.
      const internos: [string, string, () => Promise<void>][] = [
        ['/ventas', 'Ventas', async () => page.getByRole('button', { name: /^Confirmar entrega de/ }).click()],
        ['/sucursales', 'Sucursales', async () => page.getByRole('button', { name: 'Editar Centro' }).click()],
        ['/productos', 'Productos', async () => page.getByRole('button', { name: /^Fotos de Juego/ }).click()],
        ['/chats', 'Chats con clientes', async () => page.getByText('Ana R.').first().click()],
      ]
      for (const [ruta, titulo, abrir] of internos) {
        await page.goto(ruta)
        await esperarVista(page, titulo)
        await abrir()
        await esperarAnimaciones(page)
        halladas.push(...(await axe(page)).map((v) => `${ruta} (abierto): ${v}`))
      }
      await page.unrouteAll({ behavior: 'ignoreErrors' })
      await page.route('**/api/v1/sesion/refrescar', (r) => json(r, { codigo: 'AP-CU04-00', mensaje: 'sin sesión', trazaId: 't' }, 401))
      vigia.esperar(401)
      await page.goto('/ingreso')
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
      await esperarAnimaciones(page)
      halladas.push(...(await axe(page)).map((v) => `/ingreso: ${v}`))
      expect(halladas, halladas.join('\n')).toEqual([])
      vigia.verificar()
    })
  }

  test('teclado · Productos: abrir el cajón, foco adentro, Escape cierra y devuelve el foco; publicar con Enter', async ({ page }) => {
    const vigia = await prepararPortal(page)
    let publicaciones = 0
    await page.route(/\/productos\/[^/]+\/estado$/, (r) => (publicaciones++, json(r, { ...productos.ok.items[1], estado: 'PUBLICADA' })))
    await page.goto('/productos')
    await esperarVista(page, 'Productos')
    expect(await tabHasta(page, () => document.activeElement?.textContent?.trim() === 'Nuevo producto')).toBe(true)
    await page.keyboard.press('Enter')
    const cajon = page.getByRole('dialog', { name: 'Nuevo producto' })
    await expect(cajon).toBeVisible()
    expect(await page.evaluate(() => !!document.activeElement?.closest('dialog'))).toBe(true)
    await page.keyboard.press('Escape')
    await expect(cajon).toBeHidden()
    await expect(page.getByRole('button', { name: 'Nuevo producto' })).toBeFocused()
    expect(await tabHasta(page, () => /^Publicar Licuadora/.test(document.activeElement?.textContent?.trim() ?? ''))).toBe(true)
    await page.keyboard.press('Enter')
    await expect(page.getByText('ya está a la venta')).toBeVisible()
    expect(publicaciones).toBe(1)
    vigia.verificar()
  })

  test('teclado · Retirar: monto, Enter, código y comprobante con el foco puesto', async ({ page }) => {
    const vigia = await prepararPortal(page)
    await page.route('**/api/v1/sesiones/desafios', (r) => json(r, desafio, 201))
    await page.route(/\/sesiones\/desafios\/[^/]+\/verificacion$/, (r) => json(r, evidencia))
    await page.route(/\/billeteras-de-socio\/[^/]+\/retiros$/, (r) => (r.request().method() === 'POST' ? json(r, retiro, 201) : r.fallback()))
    await page.goto('/retirar')
    await esperarVista(page, 'Retirar')
    expect(await tabHasta(page, () => (document.activeElement as HTMLInputElement | null)?.getAttribute('inputmode') === 'decimal')).toBe(true)
    await page.keyboard.type('500,00')
    await page.keyboard.press('Enter')
    await expect(page.getByRole('heading', { name: 'Confirmá con tu código' })).toBeVisible()
    expect(await tabHasta(page, () => !!document.activeElement?.closest('ap-campo-otp'))).toBe(true)
    await page.keyboard.type('123456')
    await expect(page.getByRole('heading', { name: 'Pedimos tu retiro' })).toBeVisible()
    await expect(page.getByRole('region', { name: 'Pedimos tu retiro' })).toBeFocused()
    vigia.verificar()
  })
})
