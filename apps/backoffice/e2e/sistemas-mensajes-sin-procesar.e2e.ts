import { expect, test } from '@playwright/test'
import { capturar, TEMAS, VIEWPORTS, type Viewport } from './apoyo/capturas-f2'
import { abrirSesionDePruebaYNavegar } from './apoyo/sesion-de-prueba'

/**
 * CU-191 · Sistemas › Mensajes sin procesar: prueba visual en 3 anchos × 2 temas. **Las respuestas de `auditoria` son un
 * doble declarado** con la forma del contrato: el recorrido con Kafka real lo prueban las pruebas del servicio.
 */
const PERMISOS = ['ACCESOS_ADMINISTRAR', 'TABLERO_SISTEMAS_VER', 'INCIDENTE_GESTIONAR']
const MENSAJES = Array.from({ length: 6 }, (_, i) => ({
  topico: ['aportaya.aportes.periodo_recaudado', 'aportaya.entregas.desembolso_acreditado'][i % 2],
  particion: 0,
  posicion: i,
  eventoId: `evento-${i}`,
  motivo: ['Un sistema del que depende no respondió a tiempo.', 'La base de datos falló o estaba ocupada.'][i % 2],
  cayo: '2026-12-27T10:00:00Z',
  reprocesos: i === 5 ? 3 : 0,
  situacion: i === 5 ? 'ESTACIONADO' : 'PENDIENTE',
}))

test('mensajes sin procesar: lista, confirmación y reproceso', async ({ page }) => {
  const errores: string[] = []
  page.on('console', (m) => m.type() === 'error' && errores.push(`${m.text()} ${m.location().url}`))
  const json = (cuerpo: unknown) => ({ status: 200, contentType: 'application/json', body: JSON.stringify(cuerpo) })
  await page.route((u) => u.pathname.endsWith('/plataforma/colas-muertas'), (r) => r.fulfill(json({ disponible: true, recortada: true, ultimosPorParticion: 100, mensajes: MENSAJES })))
  const envios = [
    { servicio: 'aportes', eventoId: 'a0000000-0000-4000-8000-0000000000e1', tipo: 'aportes.pago_acreditado', agotado: true, intentos: 5, ocurridoEn: '2026-12-27T10:00:00Z', motivo: 'La cola de mensajes no respondió a tiempo o el destino no existe.' },
    { servicio: 'erp', eventoId: 'a0000000-0000-4000-8000-0000000000e2', tipo: 'erp.asiento_contabilizado', agotado: false, intentos: 2, ocurridoEn: '2026-12-27T11:00:00Z', motivo: 'El servicio no pudo armar el mensaje.' },
  ]
  await page.route((u) => u.pathname.endsWith('/plataforma/envios-fallidos'), (r) => r.fulfill(json({ envios, hayMas: true })))
  await page.route((u) => u.pathname.endsWith('/reprocesos'), (r) => r.fulfill(json({ republicados: 3, estacionados: 0 })))
  await abrirSesionDePruebaYNavegar(page, PERMISOS, 'PLATAFORMA', '/sistemas/mensajes-sin-procesar')
  await expect(page.getByRole('row').filter({ hasText: 'Apartado' }).first()).toBeVisible()
  const recorrer = async (nombre: string) => {
    for (const v of Object.keys(VIEWPORTS) as Viewport[]) for (const t of TEMAS) await capturar(page, 'cu191', nombre, v, t)
  }
  await expect(page.getByText('Puede haber más mensajes')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Envíos que no salieron' })).toBeVisible()
  await expect(page.getByText('El servicio no pudo armar el mensaje.').first()).toBeVisible()
  await recorrer('mensajes')
  await page.getByRole('button', { name: 'Reprocesar aportaya.aportes.periodo_recaudado' }).first().click()
  const dialogo = page.getByRole('dialog', { name: 'Reprocesar mensajes' })
  await expect(dialogo.getByRole('button', { name: 'Reprocesar' })).toBeDisabled()
  await dialogo.getByLabel('Motivo').fill('Se corrigió el permiso de la base')
  await recorrer('mensajes-confirmar')
  await dialogo.getByRole('button', { name: 'Reprocesar' }).click()
  await expect(dialogo).toBeHidden()
  await expect(page.getByText('Se volvieron a entregar 3')).toBeVisible()
  // `/sesion/correo` no tiene doble en la sesión de prueba: su 404 es del armado, no de esta pantalla.
  expect(errores.filter((e) => !e.includes('/sesion/correo'))).toEqual([])
})
