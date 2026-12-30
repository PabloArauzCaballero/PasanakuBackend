import { expect, test, type Page } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'
import { CATALOGO, servirCatalogo } from './apoyo/tableros-sinteticos'

/**
 * L5 (2026-12-12) · visual proof of the four broken visuals: the primary button in dark mode (alta de usuario
 * interno), the role cards without background/border, the uneven card heights of the catalog «Vista general», and the
 * loose catalog sentences. **Simulated backend, declared**: endpoints answered with `page.route` and SYNTHETIC data
 * shaped like the identity contract; the catalog is the generated `catalogo-datos.json`. Screenshots go to
 * `CAPTURAS_L5` (default `.playwright/backoffice/visual/l5/`, gitignored), never to the repo.
 */
const DIR = process.env['CAPTURAS_L5'] ?? '../../.playwright/backoffice/visual/l5'
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const PERMISOS = ['USUARIOS_INTERNOS_GESTIONAR', 'ACCESOS_ADMINISTRAR', 'ROLES_INTERNOS_GESTIONAR', 'TABLERO_SISTEMAS_VER']

const rol = (n: number) => ({
  id: `0b10c0e0-0000-4000-8000-00000000a0${n}`, codigo: `ROL_SINTETICO_${n}`, nombre: `Rol sintético ${n}`, ambito: 'GLOBAL', departamento: 'OPERACIONES',
  descripcion: 'Rol de prueba', esSistema: false, permisos: ['TABLERO_VER'],
})
const SOLICITUDES = [
  { id: '0b10c0e0-0000-4000-8000-00000000b001', tipo: 'CREAR', codigo: 'ROL_PENDIENTE', nombre: 'Rol pendiente de aprobación', permisos: ['REVERSO_AUTORIZAR'], motivo: 'Nuevo puesto aprobado', propuestaPor: '0b10c0e0-0000-4000-8000-000000000999', propuestaEn: '2026-11-25T10:00:00Z', venceEn: '2099-12-02T10:00:00Z', recibirian: [], permisosDeRiesgo: ['REVERSO_AUTORIZAR'] },
]
const permiso = (codigo: string, riesgo: string) => ({ id: `p-${codigo}`, codigo, descripcion: 'Permiso de prueba', recurso: 'x', accion: 'y', nivelRiesgo: riesgo, exigeMotivo: false, requiereMfa: false })

const json = (page: Page, patron: RegExp, cuerpo: unknown) => page.route(patron, (r) => r.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) }))

async function abrir(page: Page, viewport: (typeof VIEWPORTS)[number], tema: (typeof TEMAS)[number], ruta: string): Promise<string[]> {
  const errores: string[] = []
  page.on('console', (m) => {
    if (m.type() === 'error') errores.push(m.text())
  })
  await json(page, /\/roles\?asignablesAPersonalInterno/, [rol(1), rol(2)])
  await json(page, /\/roles\/solicitudes/, SOLICITUDES)
  await json(page, /\/permisos(\?|$)/, [permiso('TABLERO_VER', 'BAJO'), permiso('REVERSO_AUTORIZAR', 'ALTO')])
  await json(page, /\/usuarios-internos(\?|$)/, [])
  await servirCatalogo(page, CATALOGO)
  await page.setViewportSize({ width: viewport.width, height: viewport.height })
  await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
  await iniciarSesionDePrueba(page, PERMISOS)
  await navegarSinRecargar(page, ruta)
  return errores
}
const captura = (page: Page, nombre: string, viewport: (typeof VIEWPORTS)[number], tema: string, completa = false) =>
  page.screenshot({ path: `${DIR}/${nombre}-${viewport.nombre}-${tema}.png`, animations: 'disabled', fullPage: completa })

for (const viewport of VIEWPORTS) {
  for (const tema of TEMAS) {
    test(`alta de usuario interno, botón primario — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema, '/sistemas/usuarios-internos')
      await page.getByRole('button', { name: 'Dar de alta' }).first().click()
      const dialogo = page.getByRole('dialog', { name: 'Dar de alta un usuario interno' })
      await expect(dialogo).toBeVisible()
      const crear = dialogo.getByRole('button', { name: 'Crear usuario' })
      // Paint the enabled state without filling the whole form: what is under test is the token, not the form.
      await crear.evaluate((b) => b.removeAttribute('disabled'))
      await crear.scrollIntoViewIfNeeded()
      const { color, fondo } = await crear.evaluate((b) => ({ color: getComputedStyle(b).color, fondo: getComputedStyle(b).backgroundColor }))
      test.info().annotations.push({ type: 'colores', description: `${tema}: texto ${color} sobre ${fondo}` })
      await captura(page, 'alta-usuario', viewport, tema)
      expect(errores).toEqual([])
    })

    test(`roles internos, tarjetas y formulario — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema, '/sistemas/roles-internos')
      await expect(page.getByText(/Rol pendiente de aprobación/).first()).toBeVisible()
      await captura(page, 'roles-solicitudes', viewport, tema, true)
      await page.getByRole('button', { name: 'Nuevo rol' }).click()
      await expect(page.getByRole('dialog')).toBeVisible()
      await captura(page, 'roles-formulario', viewport, tema)
      expect(errores).toEqual([])
    })

    test(`catálogo, vista general de enlace_pago_rapido — ${viewport.nombre} × ${tema}`, async ({ page }) => {
      const errores = await abrir(page, viewport, tema, '/tablero/catalogo-de-datos/aportes/enlace_pago_rapido')
      await expect(page.getByRole('heading', { level: 1, name: 'aportes.enlace_pago_rapido' })).toBeVisible()
      const alturas = await page.locator('ap-vista-general > ap-seccion-clave-valor').evaluateAll((els) =>
        els.map((e) => ({ top: Math.round(e.getBoundingClientRect().top), alto: Math.round(e.getBoundingClientRect().height) })))
      test.info().annotations.push({ type: 'alturas', description: JSON.stringify(alturas) })
      // Cards sharing a row (same top) must be equally tall.
      const porFila = Object.groupBy(alturas, (a) => String(a.top))
      for (const fila of Object.values(porFila)) expect(new Set(fila!.map((a) => a.alto)).size).toBe(1)
      await captura(page, 'catalogo-vista-general', viewport, tema, true)
      expect(errores).toEqual([])
    })
  }
}

// Layer-specific visual proof for L8/L9/L11/L12. All data here is explicitly synthetic.
const TARIFA = { tarifarioId: 't-cierre', codigo: 'TAR-SINTETICO', version: 2, nombre: 'Versión sintética', estado: 'VIGENTE', monedaBase: 'BOB', vigenteDesde: '2026-11-01T04:00:00Z', diasPreaviso: 0 }
const CATALOGO_OPERATIVO = { codigo: 'CIERRE_SINTETICO', nombre: 'Catálogo sintético', dueno: 'Operación de prueba', version: '1.0.0', totalElementos: 0, elementosActivos: 0, vigenteDesde: '2026-01-01', estado: 'VIGENTE', descripcion: 'Datos de prueba sin base normativa real.', tablaFisica: 'auditoria.elemento_catalogo_operativo', baseNormativa: 'Escenario sintético de validación' }
for (const viewport of VIEWPORTS) for (const tema of TEMAS) {
  test(`módulos integrados: tarifario, mensajería, catálogos y grafo — ${viewport.nombre} × ${tema}`, async ({ page }) => {
    const errores: string[] = []
    page.on('pageerror', (e) => errores.push(e.message))
    await page.setViewportSize(viewport)
    await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
    await json(page, /\/tarifas\/tarifarios(\?|$)/, { items: [TARIFA] })
    await json(page, /\/notificaciones\/plantillas(\?|$)/, { items: [] })
    await json(page, /\/notificaciones\/estado$/, { despachoHabilitado: true, canales: [
      { canal: 'CORREO', estado: 'ACTIVO', proveedoresActivos: 1, proveedoresInactivos: 0 },
      { canal: 'WHATSAPP', estado: 'SIN_CONFIGURAR', proveedoresActivos: 0, proveedoresInactivos: 0 },
    ] })
    await json(page, /\/auditoria\/catalogos(\?|$)/, [CATALOGO_OPERATIVO])
    await json(page, /\/auditoria\/catalogos\/CIERRE_SINTETICO$/, CATALOGO_OPERATIVO)
    await json(page, /\/auditoria\/catalogos\/CIERRE_SINTETICO\/elementos(\?|$)/, [])
    await iniciarSesionDePrueba(page, ['ver:configuracion', 'ver:sistemas', 'TARIFARIO_PROPONER', 'AUDITORIA_LEER', 'ADMIN_PLATAFORMA', 'CATALOGO_EDITAR', 'TABLERO_SISTEMAS_VER'])
    await navegarSinRecargar(page, '/configuracion/tarifario')
    await page.getByRole('button', { name: 'Nueva versión', exact: true }).click()
    await expect(page.getByRole('heading', { level: 2, name: /Nueva versión de TAR-SINTETICO/ })).toBeVisible()
    await expect(page.getByText(/conserva los conceptos, precios y reglas/)).toBeVisible()
    await captura(page, 'cierre-tarifario', viewport, tema, true)
    await navegarSinRecargar(page, '/configuracion/mensajeria')
    await expect(page.getByRole('heading', { level: 2, name: 'Estado de la mensajería' })).toBeVisible()
    await expect(page.getByText('Despachador encendido:', { exact: false })).toBeVisible()
    await captura(page, 'cierre-mensajeria', viewport, tema, true)
    await navegarSinRecargar(page, '/sistemas/catalogos-operativos/CIERRE_SINTETICO')
    await expect(page.getByRole('heading', { level: 1, name: 'Catálogo sintético' })).toBeVisible()
    await page.getByRole('button', { name: 'Agregar elemento', exact: true }).click()
    await expect(page.getByRole('dialog')).toBeVisible()
    await captura(page, 'cierre-catalogos', viewport, tema, true)
    await page.keyboard.press('Escape')
    await navegarSinRecargar(page, '/sistemas/flujos')
    await expect(page.getByRole('heading', { level: 1, name: 'Mapa de flujos del sistema' })).toBeVisible()
    await expect(page.locator('ap-grafo-de-flujo')).toBeVisible()
    // Dato de S1 (2026-12-25): a 390 px «(UsuariosInternosControllerWebTest);» salía del recuadro de huecos.
    const fuera = await page.locator('ap-alerta').evaluateAll((alertas) =>
      alertas.flatMap((a) => [...a.querySelectorAll<HTMLElement>('.hueco')].filter((h) => h.scrollWidth > h.clientWidth).map((h) => h.textContent?.slice(0, 60))))
    expect(await page.locator('ap-alerta .hueco').count(), 'hay huecos que medir').toBeGreaterThan(0)
    expect(fuera, 'cada hueco cabe en su recuadro').toEqual([])
    await captura(page, 'cierre-flujos', viewport, tema, true)
    expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0)
    if (viewport.nombre === 'movil') {
      // L8 H3.S1.M9: el grafo «ajustado al ancho» es la segunda vista del teléfono y va en el mismo artifact.
      await page.getByRole('button', { name: 'Ajustar al ancho' }).click()
      await captura(page, 'cierre-flujos-ajustado', viewport, tema, true)
    }
    expect(errores).toEqual([])
  })
}
