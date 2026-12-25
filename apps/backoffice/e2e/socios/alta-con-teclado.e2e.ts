import { expect, test, type Locator, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from '../apoyo/sesion-e2e'
import { instalarDoble } from './doble-del-alta'

/**
 * E7 — Los siete pasos del alta SIN mouse (WCAG 2.2, 2.1.1 y 2.4.7): se llega a cada control con Tab, se activa con Enter
 * o Espacio, y cada control enfocado muestra su foco. **Backend simulado** (`doble-del-alta.ts`).
 */
const PDF = { name: 'documento.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 sintetico') }

/** Avanza con Tab hasta ese control, como lo haría una persona. Si no se llega, la prueba falla y dice a cuál. */
async function llegar(page: Page, destino: Locator, quePaso: string): Promise<void> {
  await expect(destino, quePaso).toBeVisible()
  for (let i = 0; i < 90; i++) {
    if (await destino.evaluate((e) => e === document.activeElement)) return
    await page.keyboard.press('Tab')
  }
  throw new Error(`con Tab no se llega a: ${quePaso}`)
}

/** El foco se ve: el control, o lo que lo viste, tiene contorno. */
async function conFocoVisible(destino: Locator, quePaso: string): Promise<void> {
  const seVe = await destino.evaluate((e) => {
    const contorno = (x: Element | null) => !!x && getComputedStyle(x).outlineStyle !== 'none' && parseFloat(getComputedStyle(x).outlineWidth) > 0
    const sombra = (x: Element | null) => !!x && getComputedStyle(x).boxShadow !== 'none'
    const cerca = [e, e.nextElementSibling, e.parentElement, e.closest('label'), e.closest('.caja')]
    return cerca.some((x) => contorno(x) || sombra(x))
  })
  expect(seVe, `foco visible en ${quePaso}`).toBe(true)
}

test('el alta entera, de los datos a los accesos, solo con teclado', async ({ page }) => {
  const estado = await instalarDoble(page)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, ['PUBLICIDAD_ANUNCIANTES'])
  await navegarSinRecargar(page, '/publicidad/socios')
  const boton = (nombre: string | RegExp) => page.getByRole('button', { name: nombre, exact: typeof nombre === 'string' })
  const pulsar = async (nombre: string | RegExp) => {
    await llegar(page, boton(nombre), String(nombre))
    await conFocoVisible(boton(nombre), String(nombre))
    await page.keyboard.press('Enter')
  }
  const escribir = async (etiqueta: string | RegExp, valor: string) => {
    const campo = page.getByLabel(etiqueta, { exact: typeof etiqueta === 'string' })
    await llegar(page, campo, String(etiqueta))
    await conFocoVisible(campo, String(etiqueta))
    await page.keyboard.type(valor)
  }

  await pulsar('Nuevo socio')
  await escribir('Razón social', 'Panadería Sintética SRL')
  await escribir('NIT', '1234567')
  await escribir(/Matrícula de comercio/, 'SEP-0001')
  await escribir('Domicilio legal', 'Calle Ficticia 123')
  await escribir('Correo de contacto', 'contacto@ejemplo.invalid')
  await page.keyboard.press('Enter') // desde un campo, Enter envía el formulario

  await expect(page.getByRole('region', { name: 'Documentos' })).toBeVisible()
  for (const [i, tipo] of ['NIT', 'Matrícula', 'Poder'].entries()) {
    const lista = page.getByLabel('Tipo de documento')
    await llegar(page, lista, 'Tipo de documento')
    await page.keyboard.type(tipo)
    const archivo = page.getByLabel(/Archivo \(PDF/)
    await llegar(page, archivo, 'Archivo')
    await conFocoVisible(archivo, 'Archivo')
    await archivo.setInputFiles(PDF) // el diálogo de archivos es del sistema operativo
    await pulsar('Subir documento')
    await expect(page.locator('ap-seccion-de-documentos li')).toHaveCount(i + 1)
  }
  await pulsar('Siguiente')

  await expect(page.getByRole('region', { name: 'Personas' })).toBeFocused()
  await escribir('Correo de la cuenta del representante', 'ana@ejemplo.invalid')
  await page.keyboard.press('Enter')
  await expect(page.getByText('Ana P.')).toBeVisible()
  await pulsar('Declarar beneficiarios')
  await escribir('Nombre completo', 'Dueña Sintética')
  await escribir('Documento de identidad', '7654321')
  await escribir('Participación (%)', '100')
  await pulsar('Guardar declaración')
  await expect(page.getByText('Dueña Sintética')).toBeVisible()
  await pulsar('Siguiente')

  await escribir('Entidad financiera', 'Banco Sintético')
  await escribir('Número de cuenta', '1000200030004321')
  await escribir('Titular (razón social)', 'Panadería Sintética SRL')
  await escribir('Documento del titular (NIT)', '1234567')
  await pulsar('Registrar cuenta')
  await pulsar('Verificar cuenta')
  await expect(page.getByText('Verificada', { exact: true })).toBeVisible()
  await pulsar('Pedir cribado')
  await expect(page.getByText('Sin coincidencias').first()).toBeVisible()
  await pulsar('Siguiente')

  await pulsar('Enviar a revisión')
  const decision = page.getByRole('combobox', { name: 'Decisión' })
  await llegar(page, decision, 'Decisión')
  await page.keyboard.type('Aprobar')
  await pulsar('Aprobar')
  const dialogo = page.getByRole('dialog')
  await expect(dialogo).toBeVisible()
  await expect(dialogo.locator(':focus'), 'el foco entra al diálogo').toHaveCount(1)
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  await expect(boton('Aprobar'), 'y vuelve a quien lo abrió').toBeFocused()
  await page.keyboard.press('Enter')
  await llegar(page, dialogo.getByRole('button', { name: 'Aprobar' }), 'confirmar la aprobación')
  await page.keyboard.press('Enter')
  await expect(page.locator('ap-cabecera-de-pagina ap-chip-estado')).toHaveText('Aprobado')
  await pulsar('Siguiente')

  const general = page.getByRole('radio', { name: /General/ })
  await llegar(page, general, 'paquete General')
  await conFocoVisible(general, 'paquete General')
  await page.keyboard.press('Space')
  await pulsar('Habilitar paquete')
  await expect(page.getByText(/En uso: 0 productos/)).toBeVisible()
  await pulsar('Siguiente')

  await escribir('Nombre y apellido', 'Bruno Sintético')
  await escribir('Correo', 'bruno@ejemplo.invalid')
  await page.keyboard.press('Enter')
  await expect(page.getByText(/El alta está completa/)).toBeVisible()
  expect(estado.invitaciones).toBe(1)
})
