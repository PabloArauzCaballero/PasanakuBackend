import { expect, test, type Locator, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { instalarDoble } from './doble-del-alta'

/**
 * E7 H4.S1.M1 — el asistente de alta entero **sin ratón**. **BACKEND SIMULADO** (`doble-del-alta.ts`). Cada control se
 * alcanza tabulando (si no está en el orden de foco, la prueba falla) y se acciona con teclas; no hay ningún `click`.
 */
const PDF = { name: 'documento.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 sintetico') }

/** Cuántas veces se tabula antes de darlo por inalcanzable: más que los controles de cualquier paso. */
const TOPE = 120

async function irA(page: Page, destino: Locator): Promise<void> {
  await expect(destino).toBeVisible()
  await expect(destino).toBeEnabled()
  for (let i = 0; i < TOPE; i++) {
    if (await destino.evaluate((e) => e === document.activeElement)) return
    await page.keyboard.press('Tab')
  }
  throw new Error(`no se llega con el teclado a ${destino}`)
}

async function accionar(page: Page, destino: Locator, tecla = 'Enter'): Promise<void> {
  await irA(page, destino)
  await page.keyboard.press(tecla)
}

async function escribir(page: Page, campo: Locator, texto: string): Promise<void> {
  await irA(page, campo)
  await page.keyboard.press('ControlOrMeta+a')
  await page.keyboard.type(texto)
}

/** Elige en una lista desplegable escribiendo el comienzo de la opción, como lo hace una persona. */
async function elegir(page: Page, lista: Locator, valor: string): Promise<void> {
  await irA(page, lista)
  const etiqueta = (await lista.locator(`option[value="${valor}"]`).textContent())!.trim()
  await page.keyboard.type(etiqueta)
  await expect(lista).toHaveValue(valor)
}

async function paso(page: Page, nombre: string): Promise<void> {
  await accionar(page, page.getByRole('navigation', { name: 'Pasos del alta' }).getByRole('button', { name: new RegExp(`^${nombre}`) }))
  await expect(page.getByRole('region', { name: nombre })).toBeVisible()
}

async function subir(page: Page, tipo: string): Promise<void> {
  await elegir(page, page.getByLabel('Tipo de documento'), tipo)
  const archivo = page.getByLabel(/Archivo \(PDF/)
  await irA(page, archivo)
  const [selector] = await Promise.all([page.waitForEvent('filechooser'), page.keyboard.press('Space')])
  await selector.setFiles(PDF)
  await accionar(page, page.getByRole('button', { name: 'Subir documento' }))
}

async function aprobar(page: Page): Promise<void> {
  await elegir(page, page.getByRole('combobox', { name: 'Decisión' }), 'APROBAR')
  await accionar(page, page.getByRole('button', { name: 'Aprobar', exact: true }))
  await accionar(page, page.getByRole('dialog').getByRole('button', { name: 'Aprobar' }))
}

test('socios — el alta completa se recorre entera con el teclado (backend simulado)', async ({ page }) => {
  const errores: string[] = []
  page.on('pageerror', (e) => errores.push(e.message))
  const estado = await instalarDoble(page)
  await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])
  await navegarSinRecargar(page, '/publicidad/socios')

  await accionar(page, page.getByRole('button', { name: 'Nuevo socio' }))
  await escribir(page, page.getByLabel('Razón social'), 'Panadería Sintética SRL')
  await escribir(page, page.getByLabel('NIT', { exact: true }), '1234567')
  await escribir(page, page.getByLabel(/Matrícula de comercio/), 'SEP-0001')
  await escribir(page, page.getByLabel('Domicilio legal'), 'Calle Ficticia 123')
  await escribir(page, page.getByLabel('Correo de contacto'), 'contacto@ejemplo.invalid')
  await accionar(page, page.getByRole('button', { name: 'Guardar y seguir' }))
  await expect(page.getByRole('heading', { level: 1, name: 'Panadería Sintética SRL' })).toBeVisible()

  await paso(page, 'Documentos')
  for (const tipo of ['NIT', 'MATRICULA_SEPREC', 'PODER_REPRESENTANTE']) {
    await subir(page, tipo)
    await expect(page.getByText('Vigente')).toHaveCount(estado.documentos.length)
  }
  await expect(page.locator('ap-seccion-de-documentos li')).toHaveCount(3)

  await paso(page, 'Personas')
  await escribir(page, page.getByLabel('Correo de la cuenta del representante'), 'ana@ejemplo.invalid')
  await accionar(page, page.getByRole('button', { name: 'Designar representante' }))
  await expect(page.getByText('Ana P.')).toBeVisible()
  await accionar(page, page.getByRole('button', { name: 'Declarar beneficiarios' }))
  await escribir(page, page.getByLabel('Nombre completo'), 'Dueña Sintética')
  await escribir(page, page.getByLabel('Documento de identidad'), '7654321')
  await escribir(page, page.getByLabel('Participación (%)'), '100')
  await accionar(page, page.getByRole('button', { name: 'Guardar declaración' }))
  await expect(page.getByText('Dueña Sintética')).toBeVisible()

  await paso(page, 'Decisión')
  await accionar(page, page.getByRole('button', { name: 'Enviar a revisión' }))
  await expect(page.locator('ap-cabecera-de-pagina ap-chip-estado')).toHaveText('En revisión')

  await paso(page, 'Cuenta y listas')
  await accionar(page, page.getByRole('button', { name: 'Pedir cribado' }))
  await expect(page.getByText('Sin coincidencias').first()).toBeVisible()
  await escribir(page, page.getByLabel('Entidad financiera'), 'Banco Sintético')
  await escribir(page, page.getByLabel('Número de cuenta'), '1000200030004321')
  await escribir(page, page.getByLabel('Titular (razón social)'), 'Panadería Sintética SRL')
  await escribir(page, page.getByLabel('Documento del titular (NIT)'), '1234567')
  await accionar(page, page.getByRole('button', { name: 'Registrar cuenta' }))
  await expect(page.getByText('Pendiente de verificación')).toBeVisible()
  await accionar(page, page.getByRole('button', { name: 'Verificar cuenta' }))
  await expect(page.getByText('Verificada', { exact: true })).toBeVisible()

  await paso(page, 'Decisión')
  await aprobar(page)
  await expect(page.locator('ap-cabecera-de-pagina ap-chip-estado')).toHaveText('Aprobado')

  await paso(page, 'Paquete')
  await accionar(page, page.getByRole('radio', { name: /General/ }), 'Space')
  await accionar(page, page.getByRole('button', { name: 'Habilitar paquete' }))
  await expect(page.getByText(/En uso: 0 productos/)).toBeVisible()

  await paso(page, 'Accesos')
  await escribir(page, page.getByLabel('Nombre y apellido'), 'Bruno Sintético')
  await escribir(page, page.getByLabel('Correo', { exact: true }), 'bruno@ejemplo.invalid')
  await accionar(page, page.getByRole('button', { name: 'Enviar invitación' }))
  await expect(page.getByText(/El alta está completa/)).toBeVisible()
  expect(estado.invitaciones).toBe(1)

  await accionar(page, page.getByRole('link', { name: 'Importar catálogo' }))
  await expect(page.getByRole('heading', { level: 1, name: 'Importar catálogo' })).toBeVisible()
  expect(errores).toEqual([])
})
