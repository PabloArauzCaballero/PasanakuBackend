import { expect, test, type Page } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * CU-190 · Sistemas › Errores: prueba visual en 3 anchos × 2 temas; `capturar` controla desborde y contraste. **Las
 * respuestas de `auditoria` son un doble declarado** con la forma del contrato: el recorrido real hasta la base lo prueban
 * las pruebas del servicio. Datos sintéticos.
 */
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'TABLERO_SISTEMAS_VER', 'INCIDENTE_GESTIONAR']
const ESTADOS = ['REAPARECIO', 'NUEVO', 'EN_CURSO', 'RESUELTO']
const LUGARES = ['APP_ANDROID', 'APP_WEB', 'BACKOFFICE', 'SITIO', 'APP_IOS']
const iso = (horas: number) => new Date(Date.parse('2026-12-25T16:00:00Z') - horas * 3_600_000).toISOString()
const ITEMS = Array.from({ length: 24 }, (_, i) => ({
  id: `00000000-0000-4000-8000-${String(i).padStart(12, '0')}`,
  superficie: LUGARES[i % 5],
  tipo: ['TypeError', 'ErrorDeApi', 'StateError'][i % 3],
  ...(i % 3 === 1 ? { codigo: 'AP-CU12-08' } : {}),
  pantalla: ['/billetera/recargar', '/grupos/:id/turnos', '/sistemas/outbox'][i % 3],
  estado: ESTADOS[i % 4],
  veces: 12_480 - i * 431,
  sesiones: 940 - i * 31,
  ultimaVersion: '0.1.0+212',
  primeraVezEn: iso(200),
  ultimaVezEn: iso(i),
}))
const FICHA = {
  error: ITEMS[0],
  pasos: ['Billetera.abrir (billetera.dart:10:5)', 'PantallaDeRecarga.<anonimo> (pantalla_recargar.dart:118:22)'],
  versiones: [{ version: '0.1.0+212', veces: 40, sesiones: 31, ultimaVezEn: iso(0) }, { version: '0.1.0+198', veces: 1, sesiones: 1, ultimaVezEn: iso(90) }],
  trazas: ['0123456789abcdef0123456789abcdef'],
}

async function conDoble(page: Page) {
  const json = (cuerpo: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  await page.route((u) => u.pathname.endsWith('/plataforma/errores-de-cliente'), (r) => (r.request().method() === 'GET' ? r.fulfill(json({ items: ITEMS, total: 24, descartadosUltimaHora: 0 })) : r.fulfill({ status: 202 })))
  await page.route((u) => u.pathname.includes('/plataforma/errores-de-cliente/'), (r) => r.fulfill(json(r.request().method() === 'POST' ? { ...FICHA, error: { ...ITEMS[0], estado: 'EN_CURSO' } } : FICHA)))
}

test('errores: lista, ficha y tomar uno', async ({ page }) => {
  const errores: string[] = []
  page.on('console', (m) => m.type() === 'error' && errores.push(m.text()))
  await conDoble(page)
  await abrirSesionDePruebaYNavegar(page, PERMISOS, 'PLATAFORMA', '/sistemas/errores')
  await expect(page.getByRole('row').filter({ hasText: 'Reapareció' }).first()).toBeVisible()
  const recorrer = async (nombre: string) => {
    for (const v of Object.keys(VIEWPORTS) as Viewport[]) for (const t of TEMAS) await capturar(page, 'cu190', nombre, v, t)
  }
  await recorrer('errores')
  await page.getByRole('button', { name: 'Ver TypeError en /billetera/recargar' }).first().click()
  const ficha = page.getByRole('dialog', { name: 'Detalle del error' })
  await expect(ficha.getByText('0.1.0+198')).toBeVisible()
  await expect(ficha.getByRole('button', { name: 'Tomar' })).toBeDisabled()
  await recorrer('errores-ficha')
  await ficha.getByLabel('Nota').fill('Lo estoy mirando')
  await ficha.getByRole('button', { name: 'Tomar' }).click()
  await expect(ficha.getByText('En curso')).toBeVisible()
  await expect(ficha.getByRole('button', { name: 'Tomar' })).toHaveCount(0)
  await page.keyboard.press('Escape')
  await expect(ficha).toBeHidden()
  await expect(page.getByRole('button', { name: 'Ver TypeError en /billetera/recargar' }).first()).toBeFocused()
  expect(errores).toEqual([])
})
