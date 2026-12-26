import { expect, test, type Page } from '@playwright/test'
import { arbol, foco, sinViolacionesGraves, tabularHasta } from './apoyo/accesibilidad'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { permisosDeCargo } from './apoyo/cargos'

/**
 * H12.S1.M4 · WCAG 2.2 AA de los flujos críticos del backoffice: ingreso, verificación de identidad (KYC) y conciliación
 * de custodia. «Backend simulado» (Prism + dobles de `page.route`, regla 65): NO es integración real.
 *
 * Tres miradas por flujo: (1) axe-core en claro y oscuro, 0 serias/críticas; (2) recorrido SOLO con teclado
 * (Tab/Shift+Tab/Enter/Escape) con indicador de foco visible en cada parada, orden lógico y foco atrapado en el modal;
 * (3) el árbol de accesibilidad de Chromium (`ariaSnapshot`) como DOBLE del lector de pantalla: nombre y rol de cada
 * control. Lo que NO ejercita: TalkBack/VoiceOver reales en un teléfono, ni zoom/reflujo al 400 %.
 */
const PERMISOS = ['ver:cumplimiento', 'VERIFICACION_RESOLVER', 'AUDITORIA_LEER', 'ver:operacion', 'TESORERIA']
/** `conciliarCustodia` pide CUSTODIA_CONCILIAR: lo tiene Contabilidad y no Tesorería, que mueve la plata (ADR-095). */
const CONCILIA = permisosDeCargo('CONTABILIDAD')
const CINCO = ['ANVERSO', 'REVERSO', 'SELFIE', 'PERFIL_IZQUIERDO', 'PERFIL_DERECHO']
const EXPEDIENTES = [
  { verificacionId: '0f6199ea-0000-4000-8000-000000000001', usuarioId: '0f6199ea-0000-4000-8000-0000000000a1', nombreCompleto: 'Juana Sintética Quispe', telefono: '+59170000101', correo: 'juana@ejemplo.invalid', documento: 'CI SC', estado: 'EN_REVISION', iniciadaEn: '2026-10-20T13:10:00Z', fechaExpiracionDocumento: '2031-08-08', documentoVigente: true, fotos: CINCO },
  { verificacionId: '0f6199ea-0000-4000-8000-000000000002', usuarioId: '0f6199ea-0000-4000-8000-0000000000a2', nombreCompleto: 'Mario Ejemplo Choque', telefono: '+59170000102', documento: 'CI LP', estado: 'PENDIENTE', iniciadaEn: '2026-10-22T09:00:00Z', documentoVigente: false, fotos: [] },
]

/** Doble declarado del servicio de identidad: dos expedientes sintéticos con la forma del contrato. */
async function dobleDeIdentidad(page: Page): Promise<void> {
  await page.route((u) => /\/api\/v1\/identidad\/verificaciones/.test(u.pathname), async (route) => {
    const estado = new URL(route.request().url()).searchParams.get('estado')
    return route.fulfill({ status: 200, json: estado ? EXPEDIENTES.filter((e) => e.estado === estado) : EXPEDIENTES })
  })
}

function vigilar(page: Page): string[] {
  const problemas: string[] = []
  page.on('console', (m) => { if (m.type() === 'error') problemas.push(`consola: ${m.text()}`) })
  page.on('pageerror', (e) => problemas.push(`excepción: ${e.message}`))
  return problemas
}

async function ingreso(page: Page): Promise<void> {
  await page.route('**/ingreso', async (route) => {
    const r = await route.fetch()
    await route.fulfill({ response: r, body: (await r.text()).replace('</head>', '<meta name="aportaya-gateway" content="/api/v1"></head>') })
  }, { times: 1 })
  await page.goto('/ingreso')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
}

for (const tema of ['light', 'dark'] as const) {
  test.describe(`accesibilidad · tema ${tema === 'light' ? 'claro' : 'oscuro'}`, () => {
    test.beforeEach(async ({ page }) => { await page.emulateMedia({ colorScheme: tema }) })

    test('ingreso: axe 0 serias/críticas', async ({ page }) => {
      await ingreso(page)
      await sinViolacionesGraves(page, 'ingreso')
    })

    test('verificación de identidad (KYC): axe 0 serias/críticas en la cola y en la ficha', async ({ page }) => {
      await dobleDeIdentidad(page)
      await iniciarSesionDePrueba(page, PERMISOS, 'TESORERIA')
      await navegarSinRecargar(page, '/cumplimiento/verificaciones')
      await expect(page.getByRole('table', { name: 'Verificación de identidad' })).toBeVisible()
      await sinViolacionesGraves(page, 'cola KYC')
      await navegarSinRecargar(page, `/cumplimiento/verificaciones/${EXPEDIENTES[0].verificacionId}`)
      await expect(page.getByRole('heading', { level: 1, name: 'Juana Sintética Quispe' })).toBeVisible()
      await sinViolacionesGraves(page, 'ficha KYC')
    })

    test('conciliación de custodia: axe 0 serias/críticas con el formulario y con el diálogo abiertos', async ({ page }) => {
      await iniciarSesionDePrueba(page, CONCILIA, 'CONTABILIDAD')
      await navegarSinRecargar(page, '/operacion/custodia')
      await expect(page.getByRole('heading', { level: 1, name: 'Conciliación de custodia' })).toBeVisible()
      await sinViolacionesGraves(page, 'conciliación (historial)')
      await page.getByRole('button', { name: 'Registrar conciliación' }).click()
      await expect(page.getByLabel('Identificador de la cuenta de custodia')).toBeVisible()
      await sinViolacionesGraves(page, 'conciliación (formulario)')
    })
  })
}

test('ingreso · SOLO teclado: orden Correo → Contraseña → Mostrar → Continuar → No puedo entrar, foco visible, Shift+Tab inverso y envío con Enter', async ({ page }) => {
  const problemas = vigilar(page)
  await ingreso(page)
  const ida = await tabularHasta(page, (f) => f.nombre === 'No puedo entrar')
  expect(ida.map((p) => p.nombre)).toEqual(['Correo o teléfono', 'Contraseña', 'Mostrar la contraseña', 'Continuar', 'No puedo entrar'])
  expect(ida.every((p) => p.visible)).toBe(true)
  const vuelta = await tabularHasta(page, (f) => f.nombre === 'Correo o teléfono', { atras: true })
  expect(vuelta.map((p) => p.nombre)).toEqual(['Continuar', 'Mostrar la contraseña', 'Contraseña', 'Correo o teléfono'])
  await page.keyboard.type('71234567')
  await page.keyboard.press('Tab')
  await page.keyboard.type('contrasena-e2e')
  await page.keyboard.press('Enter')
  await expect(page.getByLabel(/Código (de verificación|del autenticador|del correo)/)).toBeVisible()
  expect((await foco(page)).nombre, 'tras Enter el foco debe quedar en el código, no perderse en el <body>').toContain('Código')
  expect(problemas).toEqual([])
})

test('ingreso · árbol de accesibilidad (doble del lector): cada control con nombre y rol', async ({ page }) => {
  await ingreso(page)
  await expect(page.getByRole('main')).toMatchAriaSnapshot(`
    - heading [level=1]
    - textbox "Correo o teléfono"
    - textbox "Contraseña"
    - button "Mostrar la contraseña"
    - button "Continuar"
    - link "No puedo entrar"
  `)
})

test('KYC · SOLO teclado: llegar a «Revisar», abrir la ficha con Enter, recorrer pestañas con flechas', async ({ page }) => {
  const problemas = vigilar(page)
  await dobleDeIdentidad(page)
  await iniciarSesionDePrueba(page, PERMISOS, 'TESORERIA')
  await navegarSinRecargar(page, '/cumplimiento/verificaciones')
  const tabla = page.getByRole('table', { name: 'Verificación de identidad' })
  await expect(tabla).toBeVisible()
  await tabularHasta(page, (f) => f.nombre.startsWith('Revisar el expediente'))
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { level: 1, name: 'Juana Sintética Quispe' })).toBeVisible()
  const pestanas = page.getByRole('tab')
  await tabularHasta(page, (f) => f.rol === 'tab' || f.rol === 'button')
  const activa = page.getByRole('tab', { selected: true })
  await expect(activa).toBeFocused()
  const antes = await activa.textContent()
  await page.keyboard.press('ArrowRight')
  await expect(page.getByRole('tab', { selected: true })).not.toHaveText(antes ?? '')
  await expect(pestanas.first()).toBeVisible()
  expect(problemas).toEqual([])
})

test('KYC · árbol de accesibilidad: la cola es una tabla con nombre, encabezados de columna y enlaces con nombre propio', async ({ page }) => {
  await dobleDeIdentidad(page)
  await iniciarSesionDePrueba(page, PERMISOS, 'TESORERIA')
  await navegarSinRecargar(page, '/cumplimiento/verificaciones')
  const tabla = page.getByRole('table', { name: 'Verificación de identidad' })
  await expect(tabla).toBeVisible()
  const arb = await arbol(tabla)
  expect(arb).toContain('table "Verificación de identidad"')
  expect(arb).toContain('columnheader "Persona"')
  expect(arb).toContain('link "Revisar el expediente de Juana Sintética Quispe"')
  await expect(page.getByRole('navigation', { name: 'Secciones del backoffice' })).toBeVisible()
  await expect(page.getByRole('main').getByRole('heading', { level: 1, name: 'Verificación de identidad' })).toBeVisible()
})

test('conciliación · SOLO teclado: formulario con Tab/Enter, modal con foco atrapado, Escape cierra y devuelve el foco', async ({ page }) => {
  const problemas = vigilar(page)
  await iniciarSesionDePrueba(page, CONCILIA, 'CONTABILIDAD')
  await navegarSinRecargar(page, '/operacion/custodia')
  await expect(page.getByRole('heading', { level: 1, name: 'Conciliación de custodia' })).toBeVisible()
  await tabularHasta(page, (f) => f.nombre === 'Registrar conciliación')
  await page.keyboard.press('Enter')
  await tabularHasta(page, (f) => f.nombre.startsWith('Identificador de la cuenta'))
  await page.keyboard.type('0f6199ea-0000-4000-8000-0000000000c1')
  await page.keyboard.press('Tab')
  await page.getByLabel('Día que se concilia').fill('2026-12-10')
  await tabularHasta(page, (f) => /Bs|BOB|USD/.test(f.nombre))
  await page.keyboard.press('Space')
  await tabularHasta(page, (f) => f.nombre.startsWith('Saldo según el extracto'))
  await page.keyboard.type('1.240,00')
  await page.keyboard.press('Tab')
  await page.keyboard.type('0,00')
  await tabularHasta(page, (f) => f.nombre === 'Revisar y conciliar')
  await page.keyboard.press('Enter')
  const dialogo = page.getByRole('dialog', { name: 'Registrar una conciliación' })
  await expect(dialogo).toBeVisible()
  await sinViolacionesGraves(page, 'conciliación (diálogo abierto)')
  await expect(dialogo).toMatchAriaSnapshot(`
    - dialog "Registrar una conciliación":
      - heading "Registrar una conciliación" [level=2]
      - button "Cancelar"
      - button "Registrar la conciliación"
  `)
  expect((await foco(page)).enDialogo, 'al abrir, el foco debe entrar al diálogo').toBe(true)
  for (let i = 0; i < 6; i++) {
    await page.keyboard.press('Tab')
    const f = await foco(page)
    // El `<dialog>` modal deja el resto de la página inerte; Tab puede pasar un instante por el navegador (activeElement = body), nunca a la página.
    const enNavegador = f.rol === '' && f.nombre === ''
    expect(f.enDialogo || enNavegador, `Tab ${i + 1}: el foco escapó del diálogo a «${f.nombre}»`).toBe(true)
    if (!enNavegador) expect(f.visible, `Tab ${i + 1}: sin indicador de foco en «${f.nombre}»`).toBe(true)
  }
  for (let i = 0; i < 3; i++) {
    await page.keyboard.press('Shift+Tab')
    const f = await foco(page)
    expect(f.enDialogo || (f.rol === '' && f.nombre === ''), `Shift+Tab ${i + 1}: el foco escapó del diálogo a «${f.nombre}»`).toBe(true)
  }
  await expect(dialogo.getByRole('button')).toHaveText(['Cancelar', 'Registrar la conciliación'])
  await page.keyboard.press('Escape')
  await expect(dialogo).toBeHidden()
  expect((await foco(page)).nombre, 'al cerrar, el foco vuelve al botón que abrió el diálogo').toBe('Revisar y conciliar')
  expect(problemas).toEqual([])
})

for (const cargo of ['TESORERIA', 'ADMIN_PLATAFORMA'] as const) {
  test(`conciliación · ${cargo} ve el historial y no puede registrar`, async ({ page }) => {
    await iniciarSesionDePrueba(page, permisosDeCargo(cargo), cargo)
    await navegarSinRecargar(page, '/operacion/custodia')
    await expect(page.getByRole('heading', { level: 1, name: 'Conciliación de custodia' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Registrar conciliación' })).toHaveCount(0)
  })
}
