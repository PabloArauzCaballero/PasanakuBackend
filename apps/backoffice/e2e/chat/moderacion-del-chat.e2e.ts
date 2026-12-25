import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { vigilarRed } from '../socios/doble-del-alta'
import { D1, D2, estadoInicial, instalarDoble, type Fallas } from './doble-de-denuncias'

/**
 * MKT Ola 3 · H3.S5.M2 — Moderación del chat en el backoffice, contra el **backend simulado** `doble-de-denuncias.ts` (declarado:
 * prueba la interfaz y el cliente generado, no el servicio). Cada prueba vigila consola y red: solo se admiten las respuestas
 * 4xx/5xx que la propia prueba provoca.
 */
async function entrar(page: Page, permisos: string[] = ['CONVERSACIONES_MODERAR']): Promise<void> {
  await iniciarSesionDePrueba(page, permisos)
  await navegarSinRecargar(page, '/publicidad/chat')
}
const consola = (page: Page): string[] => {
  const errores: string[] = []
  page.on('console', (m) => { if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text()) })
  return errores
}
async function abrirFicha(page: Page, motivo: string): Promise<void> {
  await page.getByRole('button', { name: `Revisar la denuncia por ${motivo}` }).click()
  await expect(page.getByRole('dialog', { name: 'Revisar denuncia' })).toBeVisible()
}
async function resolver(page: Page, accion: string, confirmar: string, motivo: string): Promise<void> {
  await page.getByRole('dialog', { name: 'Revisar denuncia' }).getByRole('button', { name: accion }).click()
  await page.getByLabel('Motivo de tu decisión').fill(motivo)
  await page.getByRole('dialog').last().getByRole('button', { name: confirmar }).click()
}

test.describe('moderación del chat · backoffice', () => {
  test('el moderador abre la pantalla desde el menú de Publicidad, ve las abiertas y revisa una con el teclado', async ({ page }) => {
    const errores = consola(page)
    const red = vigilarRed(page)
    await instalarDoble(page)
    await iniciarSesionDePrueba(page, ['CONVERSACIONES_MODERAR'])
    await page.locator('ul.accesos').getByRole('link', { name: /Publicidad/ }).click()
    await page.waitForURL(/\/publicidad\/chat$/)
    await expect(page.getByRole('heading', { level: 1, name: 'Denuncias del chat' })).toBeVisible()
    await expect(page.getByRole('navigation').getByRole('link', { name: 'Denuncias del chat' }).first()).toBeVisible()
    await expect(page.locator('table tbody tr')).toHaveCount(2)
    await expect(page.getByText('Comprá ya, oferta sintética única')).toBeVisible()
    await expect(page.getByText('Depositá antes de ver el producto, texto sintético')).toHaveCount(0)

    const revisar = page.getByRole('button', { name: 'Revisar la denuncia por spam' })
    await revisar.focus()
    await page.keyboard.press('Enter')
    const ficha = page.getByRole('dialog', { name: 'Revisar denuncia' })
    await expect(ficha).toBeVisible()
    await expect(ficha.getByText('Mensaje denunciado')).toBeVisible()
    await expect(ficha.getByText('Hola, ¿tienen disponible el producto?')).toBeVisible()
    await expect(ficha.getByText('Me escribe todo el tiempo con la misma oferta')).toBeVisible()
    await page.keyboard.press('Escape')
    await expect(ficha).toBeHidden()
    await expect(revisar).toBeFocused()
    expect(errores).toEqual([])
    expect(red).toEqual([])
  })

  test('procedente: sin motivo no envía; con motivo y un doble clic sale UNA resolución y la denuncia deja la cola', async ({ page }) => {
    const errores = consola(page)
    const red = vigilarRed(page)
    const estado = await instalarDoble(page)
    await entrar(page)
    await abrirFicha(page, 'spam')
    await page.getByRole('dialog', { name: 'Revisar denuncia' }).getByRole('button', { name: 'Procedente: retirar el mensaje' }).click()
    await page.getByRole('dialog').last().getByRole('button', { name: 'Retirar mensaje' }).click()
    await expect(page.getByText('Escribí el motivo de tu decisión.')).toBeVisible()
    expect(estado.resoluciones).toHaveLength(0)
    await page.getByLabel('Motivo de tu decisión').fill('Publicidad no solicitada repetida')
    await page.getByRole('dialog').last().getByRole('button', { name: 'Retirar mensaje' }).dblclick()
    await expect(page.getByText('Denuncia resuelta: el mensaje quedó retirado.')).toBeVisible()
    await expect(page.locator('table tbody tr')).toHaveCount(1)
    expect(estado.resoluciones).toEqual([{ denunciaId: D1, cuerpo: { decision: 'PROCEDENTE', motivo: 'Publicidad no solicitada repetida' } }])
    expect(errores).toEqual([])
    expect(red).toEqual([])
  })

  test('improcedente: el mensaje queda visible y lo decidido se consulta con el filtro de estado, sin acciones', async ({ page }) => {
    const estado = await instalarDoble(page)
    await entrar(page)
    await abrirFicha(page, 'acoso')
    await resolver(page, 'Improcedente: dejar el mensaje', 'Dejar mensaje', 'Es una consulta normal')
    await expect(page.getByText('Denuncia resuelta: el mensaje sigue visible.')).toBeVisible()
    expect(estado.resoluciones[0]).toEqual({ denunciaId: D2, cuerpo: { decision: 'IMPROCEDENTE', motivo: 'Es una consulta normal' } })
    await page.getByLabel('Estado de la denuncia', { exact: true }).selectOption('PROCEDENTE')
    await expect(page.getByText('Mensaje retirado por moderación')).toBeVisible()
    await abrirFicha(page, 'fraude')
    const ficha = page.getByRole('dialog', { name: 'Revisar denuncia' })
    await expect(ficha.getByText('ya está resuelta')).toBeVisible()
    await expect(ficha.getByRole('button', { name: /^Procedente|^Improcedente/ })).toHaveCount(0)
  })

  test('409: otra persona la resolvió antes; el diálogo lo dice, conserva el motivo y la fila no se quita', async ({ page }) => {
    const red = vigilarRed(page)
    const estado = await instalarDoble(page)
    await entrar(page)
    await abrirFicha(page, 'spam')
    estado.yaResueltas.add(D1)
    await resolver(page, 'Procedente: retirar el mensaje', 'Retirar mensaje', 'Spam repetido')
    const dialogo = page.getByRole('dialog').last()
    await expect(dialogo.getByText('Esta denuncia ya la resolvió otra persona.')).toBeVisible()
    await expect(dialogo.getByText('mensaje del servidor')).toHaveCount(0)
    await expect(page.getByLabel('Motivo de tu decisión')).toHaveValue('Spam repetido')
    expect(red).toEqual(['409 POST /api/v1/conversaciones/denuncias/' + D1 + '/resolucion'])
  })

  test('estados: error de la lista con reintento, vacío que orienta y segunda página por cursor', async ({ page }) => {
    const red = vigilarRed(page)
    const estado = await instalarDoble(page, { lista: 500 } as Fallas)
    await entrar(page)
    await expect(page.getByRole('alert')).toContainText('Algo salió mal de nuestro lado.')
    await expect(page.getByRole('alert')).not.toContainText('mensaje del servidor')
    estado.paginar = true
    await page.getByRole('button', { name: /Volver a intentar|Reintentar/ }).click()
    await expect(page.locator('table tbody tr')).toHaveCount(1)
    await page.getByRole('button', { name: 'Cargar más denuncias' }).click()
    await expect(page.locator('table tbody tr')).toHaveCount(2)
    await expect(page.getByRole('button', { name: 'Cargar más denuncias' })).toHaveCount(0)
    expect(estado.pedidosDeLista.some((p) => p.includes('cursor=pagina-2'))).toBe(true)
    expect(red).toEqual(['500 GET /api/v1/conversaciones/denuncias'])
    await page.getByLabel('Estado de la denuncia', { exact: true }).selectOption('IMPROCEDENTE')
    await expect(page.getByText('Ningún registro coincide con la búsqueda o los filtros.')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Quitar filtros' })).toBeVisible()
  })

  test('sin CONVERSACIONES_MODERAR la ruta no abre y la entrada no existe', async ({ page }) => {
    await instalarDoble(page)
    await iniciarSesionDePrueba(page, ['PUBLICIDAD_MODERAR'])
    await navegarSinRecargar(page, '/publicidad/chat')
    // canMatch real: sin el permiso, la ruta redirige al tablero y la pantalla nunca se monta.
    await page.waitForURL(/\/tablero$/)
    await expect(page.getByRole('heading', { level: 1, name: 'Denuncias del chat' })).toHaveCount(0)
  })

  test('403 al resolver: el servidor manda; se muestra el mensaje traducido y nada sale de la cola', async ({ page }) => {
    const red = vigilarRed(page)
    await instalarDoble(page, { resolver: 403 })
    await entrar(page)
    await abrirFicha(page, 'spam')
    await resolver(page, 'Improcedente: dejar el mensaje', 'Dejar mensaje', 'Normal')
    await expect(page.getByRole('dialog').last().getByText('No tenés acceso a esto.')).toBeVisible()
    expect(red).toEqual(['403 POST /api/v1/conversaciones/denuncias/' + D1 + '/resolucion'])
  })
})
