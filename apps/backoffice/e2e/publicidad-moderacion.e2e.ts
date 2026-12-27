import { expect, test } from '@playwright/test'
import { todas } from './apoyo/capturas-f2'
import { iniciarSesionDePrueba, navegarSinRecargar } from './apoyo/sesion-e2e'

/** CU-112 · el negocio cambia la pieza mientras se modera: el servidor responde 409 y la cola trae lo nuevo. Datos SINTÉTICOS. */
const ID = '00000000-0000-4000-8000-000000000126'
const pieza = (titulo: string, version: string) => ({
  piezaCreativaId: ID,
  anuncianteId: '00000000-0000-4000-8000-000000000001',
  titulo,
  texto: 'Producto sintético',
  urlRecurso: 'https://cdn.ejemplo.test/a.png',
  tipoRecurso: 'IMAGEN',
  version: version.repeat(64),
  estadoModeracion: 'PENDIENTE',
  creadaEn: '2026-12-20T12:00:00Z',
})

test('la pieza cambió mientras se revisaba: avisa, muestra lo nuevo y la segunda decisión lleva la versión nueva', async ({ page }) => {
  const enviadas: string[] = []
  let actual = pieza('Mochila escolar', 'a')
  await iniciarSesionDePrueba(page, ['PUBLICIDAD_MODERAR'])
  await page.route((u) => u.pathname.endsWith('/api/v1/publicidad/piezas-creativas'), (r) => r.fulfill({ json: { items: [actual], proximoFecha: null, proximoId: null } }))
  await page.route((u) => u.pathname.endsWith(`/${ID}/revision`), async (r) => {
    const { versionLeida } = r.request().postDataJSON() as { versionLeida: string }
    enviadas.push(versionLeida[0])
    await (versionLeida === actual.version
      ? r.fulfill({ status: 201, json: { revisionId: ID, estadoModeracion: 'APROBADA' } })
      : r.fulfill({ status: 409, json: { codigo: 'AP-CU112-06', mensaje: 'interno', trazaId: 'tz' } }))
  })
  await navegarSinRecargar(page, '/publicidad/moderacion')
  const aprobar = async (titulo: string) => {
    await page.getByRole('button', { name: `Aprobar pieza ${titulo}` }).click()
    await page.getByRole('dialog').getByRole('button', { name: 'Aprobar pieza' }).click()
  }
  await expect(page.getByText('Mochila escolar').first()).toBeVisible()
  actual = pieza('Mochila de viaje', 'b')

  await aprobar('Mochila escolar')

  const aviso = page.getByRole('status').filter({ hasText: 'La pieza cambió mientras la revisabas' })
  await expect(aviso).toBeVisible()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(page.getByText('Mochila de viaje').first()).toBeVisible()
  await expect(page.locator('table').getByText('Mochila escolar')).toHaveCount(0)
  await todas(page, 'cu112', 'pieza-cambio')
  await page.setViewportSize({ width: 1280, height: 900 })

  await aprobar('Mochila de viaje')
  await expect(aviso).toHaveCount(0)
  await expect(page.locator('table').getByText('Aprobada')).toBeVisible()
  expect(enviadas).toEqual(['a', 'b'])
})
