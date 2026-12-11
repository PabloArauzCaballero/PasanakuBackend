import { expect, test, type Page } from '@playwright/test'
import { arbol, foco, sinViolacionesGraves, tabularHasta } from './apoyo/accesibilidad'
import { esperarVista, json, prepararPortal } from './apoyo/doble'

/**
 * H12.S1.M4 · WCAG 2.2 AA de los flujos críticos del portal del socio: ingreso, billetera y retiro, más el modal de
 * Productos. «Backend simulado» (regla 65): el doble de `apoyo/doble.ts`; NO es integración real.
 *
 * Complementa `accesibilidad.e2e.ts` (axe en las diez vistas, claro y oscuro) con lo que axe no ve: orden y foco
 * VISIBLE con Tab/Shift+Tab, el foco que no se pierde al cambiar de paso, el foco atrapado en el modal, y el árbol de
 * accesibilidad de Chromium (`ariaSnapshot`) como DOBLE DECLARADO del lector de pantalla: nombre y rol de cada control.
 * Lo que NO ejercita: TalkBack/VoiceOver reales en un teléfono, ni zoom/reflujo al 400 %.
 */
async function irAlIngreso(page: Page, respuestaDeSesion: (primeraVez: boolean) => unknown = () => ({ requiereFactorAdicional: true })): Promise<void> {
  await page.route('**/api/v1/sesion/refrescar', (r) => json(r, { codigo: 'AP-CU04-00', mensaje: 'sin sesión', trazaId: 't' }, 401))
  await page.route('**/api/v1/sesiones', (r) => json(r, respuestaDeSesion(!r.request().postDataJSON().factor)))
  await page.goto('/ingreso')
  await expect(page.getByRole('heading', { level: 1, name: 'Ingresá a tu negocio' })).toBeVisible()
}

const vigilarConsola = (page: Page): string[] => {
  const problemas: string[] = []
  page.on('console', (m) => { if (m.type() === 'error' && !/status of 401/.test(m.text())) problemas.push(`consola: ${m.text()}`) })
  page.on('pageerror', (e) => problemas.push(`excepción: ${e.message}`))
  return problemas
}

test('ingreso · SOLO teclado: orden Correo → Clave → Mostrar → Continuar, foco visible, Shift+Tab inverso; al pasar al código el foco entra al campo', async ({ page }) => {
  const problemas = vigilarConsola(page)
  await irAlIngreso(page)
  const ida = await tabularHasta(page, (f) => f.nombre === 'Continuar')
  expect(ida.map((p) => p.nombre)).toEqual(['Correo', 'Clave', 'Mostrar la contraseña', 'Continuar'])
  expect(ida.every((p) => p.visible)).toBe(true)
  const vuelta = await tabularHasta(page, (f) => f.nombre === 'Correo', { atras: true })
  expect(vuelta.map((p) => p.nombre)).toEqual(['Mostrar la contraseña', 'Clave', 'Correo'])
  await page.keyboard.type('socio@ejemplo.invalid')
  await page.keyboard.press('Tab')
  await page.keyboard.type('clave-sintetica-1')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { level: 1, name: 'Confirmá que sos vos' })).toBeVisible()
  const f = await foco(page)
  expect(f.rol, 'tras Enter el foco debe quedar en el código, no perderse en el <body>').toBe('input')
  expect(f.visible).toBe(true)
  expect(problemas).toEqual([])
})

test('ingreso · árbol de accesibilidad (doble del lector): cada control con nombre y rol', async ({ page }) => {
  await irAlIngreso(page)
  await expect(page.getByRole('main')).toMatchAriaSnapshot(`
    - heading "Ingresá a tu negocio" [level=1]
    - textbox "Correo"
    - textbox "Clave"
    - button "Mostrar la contraseña"
    - button "Continuar"
  `)
})

test('billetera · árbol de accesibilidad: cada importe se lee con su concepto (rol img con nombre) y las tablas tienen nombre', async ({ page }) => {
  const problemas = vigilarConsola(page)
  const vigia = await prepararPortal(page)
  await page.goto('/billetera')
  await esperarVista(page, 'Billetera')
  await sinViolacionesGraves(page, 'billetera')
  const arb = await arbol(page.getByRole('main'))
  for (const concepto of ['Disponible', 'Por liberar', 'En retiro']) {
    await expect(page.getByRole('group', { name: concepto }).getByRole('img', { name: new RegExp(`^${concepto}: Bs `) })).toBeVisible()
    expect(arb).toMatch(new RegExp(`img "${concepto}: Bs [\\d.,]+"`))
  }
  await expect(page.getByRole('table', { name: 'Movimientos de la billetera' }).getByRole('columnheader')).toHaveText(['Fecha', 'Concepto', 'Importe', 'Saldo después'])
  await expect(page.getByRole('table', { name: 'Retiros del negocio' }).getByRole('columnheader')).toHaveText(['Solicitado', 'Destino', 'Estado', 'Monto'])
  vigia.verificar()
  expect(problemas).toEqual([])
})

test('billetera → retiro · SOLO teclado: llegar a «Retirar» con foco visible, Enter navega, árbol del formulario con nombre y rol', async ({ page }) => {
  const vigia = await prepararPortal(page)
  await page.goto('/billetera')
  await esperarVista(page, 'Billetera')
  await tabularHasta(page, (f) => f.nombre === 'Retirar' && f.rol === 'a')
  await page.keyboard.press('Enter')
  await esperarVista(page, 'Retirar')
  await expect(page.getByRole('form', { name: '¿Cuánto querés retirar?' })).toMatchAriaSnapshot(`
    - heading "¿Cuánto querés retirar?" [level=2]
    - textbox "Monto a retirar"
    - button "Retirar todo el disponible"
    - button "Continuar"
  `)
  const ida = await tabularHasta(page, (f) => f.nombre === 'Continuar')
  expect(ida.map((p) => p.nombre)).toContain('Monto a retirar')
  await tabularHasta(page, (f) => f.nombre === 'Monto a retirar', { atras: true })
  await sinViolacionesGraves(page, 'retiro')
  vigia.verificar()
})

test('productos · modal SOLO teclado: foco atrapado en el cajón con Tab y Shift+Tab, Escape cierra y devuelve el foco al botón que lo abrió', async ({ page }) => {
  const vigia = await prepararPortal(page)
  await page.goto('/productos')
  await esperarVista(page, 'Productos')
  await tabularHasta(page, (f) => f.nombre === 'Nuevo producto')
  await page.keyboard.press('Enter')
  const cajon = page.getByRole('dialog', { name: 'Nuevo producto' })
  await expect(cajon).toBeVisible()
  expect((await foco(page)).enDialogo, 'al abrir, el foco entra al cajón').toBe(true)
  await sinViolacionesGraves(page, 'productos (cajón abierto)')
  for (const tecla of ['Tab', 'Shift+Tab'] as const) {
    for (let i = 0; i < 12; i++) {
      await page.keyboard.press(tecla)
      const f = await foco(page)
      // El `<dialog>` modal deja la página inerte; el foco puede pasar un instante por el navegador (body), nunca a la página.
      const enNavegador = f.rol === '' && f.nombre === ''
      expect(f.enDialogo || enNavegador, `${tecla} ${i + 1}: el foco escapó del cajón a «${f.nombre}»`).toBe(true)
      if (!enNavegador) expect(f.visible, `${tecla} ${i + 1}: sin indicador de foco en «${f.nombre}»`).toBe(true)
    }
  }
  await page.keyboard.press('Escape')
  await expect(cajon).toBeHidden()
  await expect(page.getByRole('button', { name: 'Nuevo producto' })).toBeFocused()
  vigia.verificar()
})
