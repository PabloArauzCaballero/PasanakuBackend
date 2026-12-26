import { expect, test, type BrowserContext, type Page } from '@playwright/test'
import { Vigia } from './apoyo/vigia'
import { iniciarSesion } from './apoyo/sesion'
import { irA } from './apoyo/portal'

/**
 * H2.S4.M5 contra el backend REAL de TEST: perfil, productos e importación del socio demo, con login real
 * (correo + clave + TOTP) y SIN `page.route`. CA: un rechazo del servidor vuelve al campo que corresponde, lo escrito
 * no se pierde y el envío no se duplica. Las pruebas provocan rechazos (entradas que el contrato del servidor no
 * admite y que el formulario deja pasar) y no persisten nada: ningún dato del socio demo cambia.
 * Serial: comparten UNA sesión (cada ingreso con TOTP espera una ventana nueva de 30 s).
 */
test.describe.configure({ mode: 'serial' })

let contexto: BrowserContext
let page: Page
let vigia: Vigia

test.beforeAll(async ({ browser }) => {
  contexto = await browser.newContext({ baseURL: 'http://127.0.0.1:4401', locale: 'es-BO', timezoneId: 'America/La_Paz', viewport: { width: 1280, height: 800 }, colorScheme: 'light' })
  page = await contexto.newPage()
  vigia = new Vigia(page)
})
test.afterAll(async () => {
  await contexto?.close()
})

test.describe('portal del socio · backend REAL de TEST · perfil, productos e importación', () => {
  test('ingreso real: correo, clave y código de la app llevan al portal, con consola y red limpias', async () => {
    await iniciarSesion(page, vigia)
    await expect(page.getByRole('navigation').first().getByRole('link', { name: 'Perfil del negocio' })).toBeVisible()
    vigia.cerrar()
  })

  test('perfil: un teléfono fuera del contrato se pinta junto a su campo sin enviar nada, lo escrito se conserva y no se guarda nada', async () => {
    await irA(page, 'Perfil del negocio', 'Perfil del negocio')
    let parches = 0
    page.on('request', (r) => {
      if (r.method() === 'PATCH' && /\/socios\/[^/]+\/perfil$/.test(new URL(r.url()).pathname)) parches++
    })
    const telefono = page.getByLabel('Teléfono de contacto')
    await telefono.fill('12')
    await page.getByRole('button', { name: 'Guardar cambios' }).click()
    // El contrato (EntradaPerfilDelSocio.telefonoContacto: ^\+?\d{7,15}$) lo rechaza: el servidor de TEST responde 400
    // AP-VAL-02 SIN `detalle.campo`, así que el portal lo valida antes de enviar y lo marca en su campo (95.3.2).
    await expect(telefono).toHaveAttribute('aria-invalid', 'true')
    await expect(page.getByText(/de 7 a 15 dígitos/)).toBeVisible()
    expect(parches, 'un teléfono que el contrato no admite no viaja al servidor').toBe(0)
    await expect(telefono).toHaveValue('12')
    await expect(page.getByText('Guardamos los cambios')).toHaveCount(0)
    // No quedó nada a medias: descartar vuelve al valor del servidor y el formulario sigue usable.
    await page.getByRole('button', { name: 'Descartar' }).click()
    await expect(telefono).not.toHaveValue('12')
    vigia.cerrar()
  })

  test('productos: una entrega a 31 días que el servidor rechaza vuelve a su campo, se envía UNA vez y no se crea el producto', async () => {
    await irA(page, 'Productos', 'Productos')
    const titulo = 'Producto E2E rechazado (sintético)'
    let altas = 0
    page.on('request', (r) => {
      if (r.method() === 'POST' && /\/socios\/[^/]+\/productos$/.test(new URL(r.url()).pathname)) altas++
    })
    await page.getByRole('button', { name: 'Nuevo producto' }).click()
    const cajon = page.getByRole('dialog', { name: 'Nuevo producto' })
    await cajon.getByLabel('Título').fill(titulo)
    await cajon.getByLabel('Precio').fill('10,00')
    await cajon.getByLabel('Categoría').selectOption({ index: 1 })
    const entrega = cajon.getByLabel('Entrega en días')
    await entrega.fill('31')
    await vigia.permitiendo([400, 422], async () => {
      await cajon.getByRole('button', { name: 'Crear producto' }).dblclick()
      await expect(entrega).toHaveAttribute('aria-invalid', 'true')
    })
    expect(altas, 'un doble clic no puede enviar dos altas').toBe(1)
    await expect(entrega).toHaveValue('31')
    await expect(cajon.getByLabel('Título')).toHaveValue(titulo)
    await page.keyboard.press('Escape')
    await expect(page.getByRole('dialog', { name: 'Nuevo producto' })).toHaveCount(0)
    await expect(page.getByText(titulo)).toHaveCount(0)
    vigia.cerrar()
  })

  test('importación: una planilla con una fila inválida muestra el error por celda, no ofrece crear nada y se descarta', async () => {
    await irA(page, 'Importar catálogo', 'Importar catálogo')
    const planilla = { name: 'productos-e2e.csv', mimeType: 'text/csv', buffer: Buffer.from('titulo,texto,precio,stock,entregaEstimadaDias,categoria,imagen,vigenteHasta\nProducto E2E invalido,,no-es-un-precio,,99,CATEGORIA_QUE_NO_EXISTE,,\n') }
    await page.getByLabel('Planilla de productos').setInputFiles(planilla)
    await page.getByLabel('Imágenes en ZIP').setInputFiles({ name: 'fotos.zip', mimeType: 'application/zip', buffer: Buffer.from('UEsDBBQAAAAAAAAAIQCDFtyMAQAAAAEAAAAFAAAAYS50eHR4UEsBAhQDFAAAAAAAAAAhAIMW3IwBAAAAAQAAAAUAAAAAAAAAAAAAAIABAAAAAGEudHh0UEsFBgAAAAABAAEAMwAAACQAAAAAAA==', 'base64') }) // un ZIP real con un texto adentro
    await page.getByRole('button', { name: 'Validar planilla' }).click()
    await expect(page.getByText(/Hay \d+ filas? con errores/)).toBeVisible()
    const tabla = page.getByRole('table', { name: 'Vista previa de la planilla' })
    await expect(tabla).toContainText('no-es-un-precio')
    await expect(tabla).toContainText(/1 error|\d+ errores/)
    await expect(page.getByRole('button', { name: /^Crear \d+ productos?$/ })).toHaveCount(0)
    await page.getByRole('button', { name: 'Descartar y cargar otra' }).click()
    await expect(page.getByText('No se creó ningún producto')).toBeVisible()
    vigia.cerrar()
  })
})
