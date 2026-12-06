import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { instalarDoble, vigilarRed } from './doble-del-alta'

/**
 * MKT Ola 2 · L3.H3.M4 — El alta completa del socio en el backoffice (CU-143/144/145). **BACKEND SIMULADO**: las
 * operaciones de publicidad y núcleo las sirve `doble-del-alta.ts` (regla 65; L1 y L2 las implementan en paralelo).
 * Recorre los tres niveles: aceptado (el alta entera), límite (aprobar con faltantes → 409 listado; planilla con
 * errores de celda) e inválido (503 del cribado, 422 del titular y de la planilla), sin errores de consola.
 */
const PDF = { name: 'documento.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 sintetico') }
const CSV = { name: 'catalogo.csv', mimeType: 'text/csv', buffer: Buffer.from('titulo,precio\nPan integral,12.50') }

/** Las únicas respuestas 4xx/5xx que el doble da a propósito en el alta completa (R0 #639 H12). */
const RED_ESPERADA: string[] = [
  '404 GET /api/v1/billeteras-de-socio/6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41/cuenta-bancaria', // aún sin cuenta del negocio
  '409 POST /api/v1/socios/expedientes/6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41/decision', // aprobar con faltantes
  '503 POST /api/v1/socios/expedientes/6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41/cribado', // listas no disponibles
  '422 PUT /api/v1/billeteras-de-socio/6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41/cuenta-bancaria', // titular distinto
  '422 POST /api/v1/socios/6e7a3f12-8b4c-4d2e-9f1a-0c5b7d9e2a41/importaciones', // planilla con errores de celda
]

function vigilarConsola(page: Page): string[] {
  const errores: string[] = []
  page.on('console', (m) => {
    // Los 4xx/5xx que el doble responde a propósito los anota el navegador como «Failed to load resource»: son esperados.
    if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errores.push(m.text())
  })
  page.on('pageerror', (e) => errores.push(e.message))
  return errores
}

async function subir(page: Page, tipo: string): Promise<void> {
  await page.getByLabel('Tipo de documento').selectOption(tipo)
  await page.getByLabel(/Archivo \(PDF/).setInputFiles(PDF)
  await page.getByRole('button', { name: 'Subir documento' }).click()
}

test.describe('socios — alta completa (backend simulado)', () => {
  test('bandeja → ficha → documentos → cribado → cuenta → aprobar → credenciales → importar catálogo', async ({ page }) => {
    const consola = vigilarConsola(page)
    const red = vigilarRed(page)
    const estado = await instalarDoble(page, { cribado: 503, planilla: 422 })
    await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])
    await navegarSinRecargar(page, '/publicidad/socios')

    await expect(page.getByRole('heading', { level: 1, name: 'Socios comerciales' })).toBeVisible()
    await expect(page.getByText('Ferretería Ficticia SA')).toBeVisible()
    await page.getByRole('button', { name: 'Abrir expediente de Panadería Sintética SRL' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Panadería Sintética SRL' })).toBeVisible()

    // límite: aprobar con faltantes → 409 explicado
    await page.getByLabel('Decisión', { exact: true }).selectOption('APROBAR')
    await page.getByRole('button', { name: 'Aprobar', exact: true }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Aprobar' }).click()
    await expect(page.getByText('Faltan requisitos para aprobar')).toBeVisible()

    for (const tipo of ['NIT', 'MATRICULA_SEPREC', 'PODER_REPRESENTANTE']) {
      await subir(page, tipo)
      await expect(page.getByText('Vigente')).toHaveCount(estado.documentos.length)
    }
    await expect(page.locator('ap-seccion-de-documentos li')).toHaveCount(3)

    // inválido → reintento: cribado con la dependencia caída
    await page.getByRole('button', { name: 'Pedir cribado' }).click()
    await expect(page.getByText(/No se cambió nada/)).toBeVisible()
    await page.getByRole('button', { name: 'Pedir cribado' }).click()
    await expect(page.getByText('Sin coincidencias')).toBeVisible()

    // inválido: titular que no es el negocio → error junto al campo, lo escrito se conserva
    await page.getByLabel('Entidad financiera').fill('Banco Sintético')
    await page.getByLabel('Número de cuenta').fill('1000200030004321')
    await page.getByLabel('Titular (razón social)').fill('Panadería Sintética SRL')
    await page.getByLabel('Documento del titular (NIT)').fill('7654321')
    await page.getByRole('button', { name: 'Registrar cuenta' }).click()
    await expect(page.getByText('El titular tiene que ser el negocio')).toBeVisible()
    await expect(page.getByLabel('Titular (razón social)')).toHaveAttribute('aria-invalid', 'true')
    await expect(page.getByLabel('Número de cuenta')).toHaveValue('1000200030004321')
    await page.getByLabel('Documento del titular (NIT)').fill('1234567')
    await page.getByRole('button', { name: 'Registrar cuenta' }).click()
    await expect(page.getByText('Pendiente de verificación')).toBeVisible()
    await expect(page.getByLabel('Banco Sintético terminada en 4321')).toBeVisible()
    await page.getByRole('button', { name: 'Verificar cuenta' }).click()
    await expect(page.getByText('Verificada', { exact: true })).toBeVisible()
    await expect(page.getByText('No falta nada: el expediente se puede aprobar.')).toBeVisible()

    // aceptado: aprobar
    await page.getByLabel('Decisión', { exact: true }).selectOption('APROBAR')
    await page.getByRole('button', { name: 'Aprobar', exact: true }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Aprobar' }).click()
    await expect(page.locator('ap-cabecera-de-pagina ap-chip-estado')).toHaveText('Aprobado')

    // credenciales: doble clic → un solo correo
    await page.getByLabel('Nombre de la persona').fill('Bruno Sintético')
    await page.getByLabel('Correo', { exact: true }).fill('bruno@ejemplo.invalid')
    await page.getByRole('button', { name: 'Enviar credenciales' }).dblclick()
    await expect(page.getByText('Invitación enviada a b***@e***.invalid.')).toBeVisible()
    expect(estado.invitaciones).toBe(1)

    // importación: 422 → errores de celda → descartar → planilla corregida → confirmar
    await page.getByRole('link', { name: 'Importar catálogo' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Importar catálogo' })).toBeVisible()
    await page.getByLabel(/Planilla/).setInputFiles(CSV)
    await page.getByRole('button', { name: 'Revisar planilla' }).click()
    await expect(page.locator('#planilla-error')).toContainText('La planilla no se pudo leer')
    await page.getByRole('button', { name: 'Revisar planilla' }).click()
    await expect(page.getByText('Error: El precio va con punto y dos decimales')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Confirmar importación' })).toHaveCount(0)
    await page.getByRole('button', { name: 'Descartar' }).click()
    await expect(page.getByText('no se creó nada')).toBeVisible()
    await page.getByLabel(/Planilla/).setInputFiles(CSV)
    await page.getByRole('button', { name: 'Revisar planilla' }).click()
    await page.getByRole('button', { name: 'Confirmar importación' }).click()
    await expect(page.getByText('Importación confirmada')).toBeVisible()

    expect(consola).toEqual([])
    expect(red, `respuestas 4xx/5xx: ${red.join(' | ')}`).toEqual(RED_ESPERADA)
  })

  test('inválido: la bandeja con el servidor caído muestra un error accionable, sin el cuerpo crudo', async ({ page }) => {
    const consola = vigilarConsola(page)
    const red = vigilarRed(page)
    await instalarDoble(page, { bandeja: 500 })
    await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])
    await navegarSinRecargar(page, '/publicidad/socios')
    await expect(page.getByRole('button', { name: /intentar/i })).toBeVisible()
    await expect(page.getByText('mensaje del servidor')).toHaveCount(0)
    expect(consola).toEqual([])
    expect(red.length, `solo el 500 provocado: ${red.join(' | ')}`).toBeGreaterThan(0)
    expect(red.every((r) => r.startsWith('500 GET '))).toBe(true)
  })

  test('sin PUBLICIDAD_ANUNCIANTES el menú no ofrece «Socios» y la navegación directa a la ruta redirige sin pedir datos', async ({ page }) => {
    const red = vigilarRed(page)
    const pedidos: string[] = []
    page.on('request', (r) => {
      if (/socios|anunciantes/i.test(new URL(r.url()).pathname)) pedidos.push(new URL(r.url()).pathname)
    })
    await instalarDoble(page)
    await iniciarSesionDePrueba(page, ['PUBLICIDAD_MODERAR'])
    await expect(page.getByRole('link', { name: 'Socios', exact: true })).toHaveCount(0)
    await navegarSinRecargar(page, '/publicidad/socios')
    await expect(page).toHaveURL(/\/tablero$/)
    expect(pedidos, 'la ruta protegida no pide la bandeja').toEqual([])
    expect(red).toEqual([])
  })
})
