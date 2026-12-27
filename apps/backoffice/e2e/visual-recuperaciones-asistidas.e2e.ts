import { expect, test } from '@playwright/test'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/**
 * CU-09 §4b · prueba visual de `/acceso/recuperaciones-asistidas` en 3 anchos × 2 temas.
 * **Backend simulado, declarado**: datos SINTÉTICOS con la forma de identidad.yaml. Prueba diseño, estados y consola; el
 * comportamiento lo prueban las de integración del servicio. Capturas en `.playwright/` (gitignored).
 */
const VIEWPORTS = [
  { nombre: 'movil', width: 390, height: 844 },
  { nombre: 'tablet', width: 834, height: 1194 },
  { nombre: 'escritorio', width: 1440, height: 900 },
] as const
const TEMAS = ['light', 'dark'] as const
const DIR = '../../.playwright/backoffice/visual/asistidas'
const RUTA = '/acceso/recuperaciones-asistidas'
const PERMISOS = ['RECUPERACION_PERSONA_VERIFICAR', 'RECUPERACION_PERSONA_APROBAR']
const PEDIDO = {
  id: '0c900000-0000-4000-8000-0000000000b1', usuarioId: '0c900000-0000-4000-8000-0000000000a1', nombres: 'Persona', apellidos: 'Sintética',
  estado: 'EN_REVISION', enviadaEn: '2026-12-20T10:00:00Z', correoNuevoDeOtraCuenta: false, perdioAutenticador: true, vecesFrenada: 1, otrosPedidosVivos: 1,
}
/** El que se frenó dos veces: se ve primero al abrir la bandeja en su propia captura. */
const EN_VIVO = { ...PEDIDO, perdioAutenticador: false, otrosPedidosVivos: 0, enVivoDesde: '2026-12-22T10:00:00Z', correoDeContacto: 'persona.sintetica@ejemplo.test' }
const FOTO = '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="200"><rect width="320" height="200" fill="#9aa"/><text x="90" y="105">foto sintética</text></svg>'
const ESTADOS = [
  { nombre: 'datos', status: 200, cuerpo: { items: [PEDIDO] }, espera: /Persona Sintética/ },
  { nombre: 'en-vivo', status: 200, cuerpo: { items: [EN_VIVO] }, espera: /Persona Sintética/ },
  { nombre: 'cerrada', status: 200, cuerpo: { items: [{ ...EN_VIVO, estado: 'RECHAZADA', viaCerrada: true, rechazadaEn: '2026-12-23T10:00:00Z', motivoRechazo: 'No se presentó a la cita (dato sintético)' }] }, espera: /Persona Sintética/ },
  { nombre: 'vacio', status: 200, cuerpo: { items: [] }, espera: /No hay pedidos con este filtro|Ningún registro de esta página coincide/ },
  { nombre: 'error', status: 503, cuerpo: { codigo: 'AP-0000', mensaje: 'x', trazaId: 'traza-visual' }, espera: /intentar/ },
] as const

for (const v of VIEWPORTS) {
  for (const tema of TEMAS) {
    for (const e of ESTADOS) {
      test(`asistidas ${e.nombre} — ${v.nombre} × ${tema}`, async ({ page }) => {
        const errores: string[] = []
        page.on('console', (m) => {
          if (m.type() === 'error' && !(e.status === 503 && m.text().includes('503'))) errores.push(m.text())
        })
        await page.route(/\/recuperaciones-asistidas(\?.*)?$/, (r) =>
          r.request().resourceType() === 'document' ? r.continue() : r.fulfill({ status: e.status, contentType: 'application/json', body: JSON.stringify(e.cuerpo) }))
        await page.route(/\/recuperaciones-asistidas\/[^/]+\/fotos\//, (r) => r.fulfill({ status: 200, contentType: 'image/svg+xml', body: FOTO }))
        await page.setViewportSize({ width: v.width, height: v.height })
        await page.emulateMedia({ colorScheme: tema, reducedMotion: 'reduce' })
        await iniciarSesionDePrueba(page, PERMISOS)
        await navegarSinRecargar(page, RUTA)
        await expect(page.getByText(e.espera).first()).toBeVisible()
        await page.screenshot({ path: `${DIR}/${e.nombre}.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
        if (e.nombre === 'datos') {
          await page.getByRole('button', { name: 'Revisar el pedido de Persona Sintética' }).click()
          await expect(page.getByRole('img', { name: /Foto de Persona/ })).toHaveCount(3)
          await expect(page.getByText('Ya se frenó un pedido por esta cuenta')).toBeVisible()
          await page.screenshot({ path: `${DIR}/revision.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
          await page.getByRole('button', { name: 'Verificar identidad' }).click()
          await expect(page.getByRole('dialog')).toBeVisible()
          await page.screenshot({ path: `${DIR}/firma.${v.nombre}.${tema}.png`, animations: 'disabled' })
        }
        if (e.nombre === 'en-vivo') {
          await page.getByRole('button', { name: 'Revisar el pedido de Persona Sintética' }).click()
          await expect(page.getByRole('img', { name: /Foto de Persona/ })).toHaveCount(3)
          await expect(page.getByText('persona.sintetica@ejemplo.test')).toBeVisible()
          await page.screenshot({ path: `${DIR}/en-vivo-revision.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
          await page.getByRole('button', { name: 'Verificar identidad' }).click()
          await expect(page.getByRole('button', { name: 'La vi en vivo: es ella' })).toBeVisible()
          await page.screenshot({ path: `${DIR}/en-vivo-firma.${v.nombre}.${tema}.png`, animations: 'disabled' })
        }
        if (e.nombre === 'cerrada') {
          await page.getByRole('button', { name: 'Revisar el pedido de Persona Sintética' }).click()
          await expect(page.getByRole('img', { name: /Foto de Persona/ })).toHaveCount(3)
          await expect(page.getByRole('button', { name: 'Volver a aceptar pedidos' })).toBeVisible()
          await page.screenshot({ path: `${DIR}/cerrada-revision.${v.nombre}.${tema}.png`, fullPage: true, animations: 'disabled' })
        }
        expect(errores, 'consola sin errores inesperados').toEqual([])
      })
    }
  }
}
