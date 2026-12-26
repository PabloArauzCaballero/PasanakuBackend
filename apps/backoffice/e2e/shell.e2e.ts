import { expect, test } from '@playwright/test'
import { capturar, todas } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { SISTEMAS, servir } from './apoyo/tableros-sinteticos'

/**
 * El shell con la anatomía del portal de Atlas (plan backoffice-como-atlas, H2): menú por grupos con
 * una entrada por sección (siete desde el recorte del 2026-10-26), pestañas con las pantallas de la sección activa (2026-10-21), migas y título en la cabecera, buscador global, menú de quien
 * opera y, en el celular, el cajón que abre la hamburguesa. Login real de CU-04 contra Prism; las
 * pantallas de abajo son las reales (la de outbox lee del mock).
 */
const P = 'h2'
const PERMISOS = ['TABLERO_SISTEMAS_VER', 'ACCESOS_ADMINISTRAR', 'VERIFICACION_RESOLVER', 'RECARGA_VER', 'CONTABILIDAD_ERP_CERRAR']

test('escritorio: grupos, pestañas de la sección activa, migas y título; capturas en 3 anchos × 2 temas', async ({ page }) => {
  await servir(page, '/indicadores', { cuerpo: SISTEMAS })
  await iniciarSesionDePrueba(page, PERMISOS, 'PLATAFORMA')
  await navegarSinRecargar(page, '/sistemas/outbox')
  const menu = page.getByRole('navigation', { name: 'Secciones del backoffice' })
  // «Plataforma» es un rótulo fijo (2026-10-28): un enlace con ícono, nada que plegar.
  await expect(menu.getByRole('link', { name: 'Plataforma' })).toHaveAttribute('href', '/sistemas/servicios')
  await expect(menu.locator('[aria-expanded]')).toHaveCount(0)
  // Las pantallas de la sección están fijas debajo de ella (2026-10-28): la actual se marca con aria-current.
  await expect(menu.getByRole('link', { name: 'Sistemas' })).toHaveClass(/activo/)
  await expect(menu.getByRole('link', { name: 'Outbox por servicio' })).toHaveAttribute('aria-current', 'page')
  // Sin pestañas de sección (2026-10-28, `5d0f8d99`): Outbox se lista en el menú dentro de su subgrupo «Integraciones».
  await expect(menu.getByRole('list', { name: 'Integraciones' }).getByRole('link', { name: 'Outbox por servicio' })).toHaveAttribute('aria-current', 'page')
  await expect(page.getByRole('navigation', { name: 'Pantallas de Sistemas' })).toHaveCount(0)
  // Una sola línea de migas: sección › pantalla actual. «Inicio» está en el menú lateral y el grupo en las pestañas (2026-10-27).
  const migas = page.getByRole('navigation', { name: 'Migas de pan' })
  await expect(migas).not.toContainText('Inicio')
  await expect(migas).toContainText('Sistemas')
  await expect(migas).not.toContainText('Integraciones')
  await expect(migas.locator('[aria-current="page"]')).toHaveText('Outbox por servicio')
  await expect(page.locator('.titulo-vista')).toHaveText('Outbox por servicio')
  await todas(page, P, 'shell-outbox')

  // El rótulo no se pliega y abre su primera sección; sus entradas siguen a la vista desde cualquier sección.
  await page.setViewportSize({ width: 1280, height: 900 })
  // Sin «Inicio» en el menú: al inicio se vuelve con el logo.
  await page.getByRole('link', { name: /AportaYa/ }).first().click()
  await expect(page).toHaveURL(/\/tablero$/)
  await expect(menu.getByRole('link', { name: 'Sistemas' })).toBeVisible()
  await menu.getByRole('link', { name: 'Plataforma' }).click()
  await expect(page).toHaveURL(/\/sistemas\/servicios$/)
  await expect(menu.getByRole('link', { name: 'Servicios y SLO' })).toHaveAttribute('aria-current', 'page')
})

test('cabecera: el menú de usuario muestra el rol y ofrece salir; el buscador abre una pantalla con el teclado', async ({ page }) => {
  await iniciarSesionDePrueba(page, PERMISOS, 'PLATAFORMA')
  await navegarSinRecargar(page, '/tablero')
  // La cabecera muestra el rol del token en texto legible (el guard de Sistemas exige PLATAFORMA o SEGURIDAD).
  await page.locator('[data-tutorial-id="cabecera-rol"]').click()
  // El disparador del menú de cuenta, no el grupo «Plataforma» del menú lateral (mismo texto).
  await expect(page.getByRole('banner').getByRole('button', { name: /Plataforma/, expanded: true })).toBeVisible()
  await expect(page.getByRole('menu', { name: 'Cuenta' })).toBeVisible()
  // Ayuda vive acá desde el recorte del menú lateral; cada opción con ícono y texto. L2: «Mi perfil» lleva al autenticador.
  await expect(page.getByRole('menuitem')).toHaveText(['Mi perfil', 'Centro de ayuda', 'Cambiar mi clave', 'Salir'])
  await capturar(page, P, 'menu-de-usuario', 'escritorio', 'light')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('menu', { name: 'Cuenta' })).toBeHidden()

  await page.keyboard.press('ControlOrMeta+K')
  const buscador = page.getByRole('combobox', { name: 'Buscar en el backoffice' })
  await expect(buscador).toBeFocused()
  await buscador.fill('outb')
  await expect(page.getByRole('option', { name: /Outbox por servicio/ })).toBeVisible()
  await capturar(page, P, 'buscador', 'escritorio', 'dark')
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/\/sistemas\/outbox$/)
})

test('celular: la hamburguesa abre el cajón con el menú y navegar lo cierra', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 })
  await iniciarSesionDePrueba(page, PERMISOS, 'PLATAFORMA')
  await navegarSinRecargar(page, '/tablero')
  await expect(page.getByRole('navigation', { name: 'Secciones del backoffice' })).toHaveCount(0)
  await page.getByRole('button', { name: 'Abrir el menú' }).click()
  const cajon = page.getByRole('dialog', { name: 'Secciones' })
  await expect(cajon).toBeVisible()
  await capturar(page, P, 'cajon-menu', 'movil', 'light')
  await cajon.getByRole('link', { name: 'Sistemas' }).click()
  await expect(page).toHaveURL(/\/sistemas/)
  await expect(cajon).toBeHidden()
})

test('cabecera: si no se puede bajar la guía, la pantalla sigue y el enlace lleva a la guía; al navegar se recupera', async ({ page }) => {
  let sinRed = true
  let cortados = 0
  // El archivo de la guía se reconoce por su contenido: su nombre cambia en cada compilación.
  await page.route('**/*.js', async (route) => {
    if (!sinRed) return route.continue()
    const respuesta = await route.fetch()
    if (!(await respuesta.text()).includes('proc-verificacion-identidad')) return route.fulfill({ response: respuesta })
    cortados++
    return route.abort('internetdisconnected')
  })
  const caidas: string[] = []
  page.on('pageerror', (e) => caidas.push(e.message))
  await iniciarSesionDePrueba(page, PERMISOS, 'PLATAFORMA')
  await navegarSinRecargar(page, '/sistemas/outbox')
  const enlace = page.getByRole('link', { name: 'Ver procedimiento de esta pantalla' })
  await expect(enlace).toHaveAttribute('href', '/ayuda/procedimientos')
  expect(cortados).toBeGreaterThan(0)
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()

  sinRed = false
  await navegarSinRecargar(page, '/sistemas/bitacora')
  await expect(enlace).toHaveAttribute('href', /^\/ayuda\/procedimientos#proc-/)
  expect(caidas).toEqual([])
})

test('cabecera: si se navega mientras la guía se está pidiendo y ese pedido falla, se vuelve a pedir sin esperar otra navegación', async ({ page }) => {
  const enVuelo: (() => void)[] = []
  let sinRed = true
  let retener = false
  await page.route('**/*.js', async (route) => {
    if (!sinRed) return route.continue()
    const respuesta = await route.fetch()
    const texto = await respuesta.text()
    if (!texto.includes('function anclaDeProcedimiento')) return route.fulfill({ response: respuesta })
    if (retener) await new Promise<void>((soltar) => enVuelo.push(soltar))
    return route.abort('internetdisconnected')
  })
  await iniciarSesionDePrueba(page, PERMISOS, 'PLATAFORMA')
  const enlace = page.getByRole('link', { name: 'Ver procedimiento de esta pantalla' })
  await expect(enlace).toHaveAttribute('href', '/ayuda/procedimientos')
  retener = true
  await navegarSinRecargar(page, '/sistemas/outbox')
  await expect.poll(() => enVuelo.length).toBeGreaterThan(0)

  // Ese pedido sigue en vuelo, ya sin remedio, cuando la persona cambia de pantalla.
  await navegarSinRecargar(page, '/sistemas/bitacora')
  await expect(page).toHaveTitle(/Registro del sistema/)
  sinRed = false
  enVuelo.forEach((soltar) => soltar())
  await expect(enlace).toHaveAttribute('href', /^\/ayuda\/procedimientos#proc-/)
})
