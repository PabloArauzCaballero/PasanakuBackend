import { readFileSync } from 'node:fs'
import { randomUUID } from 'node:crypto'
import { expect, test, type Page } from '@playwright/test'
import { leerCatalogoDeRoles } from '../../src/app/nucleo/catalogo-de-roles.pruebas'
import { abrirComo, bien, masFilas, personas, type Persona } from './apoyo'

/** Todo desde la pantalla y contra el ERP real: proveedor, orden, aprobación, factura, aprobación y pago, con tres personas. */
const CARPETA = '../../.playwright/backoffice/visual/e14/real'
const { tokenDe } = leerCatalogoDeRoles(readFileSync('../../sql/60_semillas/10-roles-y-permisos.sql', 'utf8'))
const [id1, id2, id3] = personas(3)
const conRol = (id: string, rol: string): Persona => ({ id, permisos: tokenDe(rol) })
const [ana, beto, tito] = [conRol(id1!, 'CONTABILIDAD'), conRol(id2!, 'CONTABILIDAD'), conRol(id3!, 'TESORERIA')]
const fila = (page: Page, texto: string) => page.getByRole('row').filter({ hasText: texto })
const pestana = (page: Page, nombre: string) => page.getByRole('tab', { name: nombre }).click()

test('del proveedor nuevo al pago, sin salir de la pantalla', async ({ browser }) => {
  const marca = randomUUID().slice(0, 6).toUpperCase()
  const [proveedor, oc, factura] = [`Imprenta Ñandú ${marca}`, `OC-${marca}`, `F-${marca}`]
  const a = await abrirComo(browser, ana, '/contabilidad/compras')
  const p = a.page
  const alta = async (nombre: string) => {
    await p.getByRole('button', { name: 'Nuevo proveedor' }).click()
    await p.getByLabel('Nombre o razón social').fill(nombre)
    await p.getByLabel('NIT o documento').fill(`DOC-${marca}`)
    await p.getByRole('button', { name: 'Dar de alta' }).click()
  }
  await pestana(p, 'Proveedores')
  await alta(proveedor)
  await expect(p.getByText('Proveedor dado de alta')).toBeVisible()
  await alta('Otro nombre')
  await expect(p.getByText(`Ese documento ya es de «${proveedor}»`)).toBeVisible()
  await expect(p.getByRole('row').filter({ hasText: 'Otro nombre' })).toHaveCount(0)
  await p.screenshot({ path: `${CARPETA}/alta-proveedor.png` })

  await pestana(p, 'Órdenes de compra')
  await p.getByRole('button', { name: 'Nueva orden de compra' }).click()
  await p.getByLabel('Buscar proveedor').fill(`imprenta nandu ${marca}`.toLowerCase())
  await expect(p.getByLabel('Proveedor', { exact: true }).locator('option')).toHaveCount(2)
  await p.getByLabel('Proveedor', { exact: true }).selectOption({ index: 1 })
  await p.getByLabel('Número de la orden').fill(oc)
  await p.getByLabel('Qué se compra').fill('Volantes de ensayo')
  await p.getByLabel('Monto total').fill('1.240,50')
  await p.screenshot({ path: `${CARPETA}/alta-orden.png` })
  await p.getByRole('button', { name: 'Crear la orden' }).click()
  await expect(fila(p, oc)).toContainText('La creaste vos')
  await expect(fila(p, oc).getByRole('button')).toHaveCount(0)

  const b = await abrirComo(browser, beto, '/contabilidad/compras')
  await fila(b.page, oc).getByRole('button', { name: /Aprobar/ }).click()
  await b.page.getByRole('button', { name: 'Aprobar la orden', exact: true }).click()
  await expect(b.page.getByText('Orden aprobada')).toBeVisible()

  await pestana(p, 'Anulaciones')
  await pestana(p, 'Órdenes de compra')
  const cargar = async (numero: string, monto: string) => {
    await fila(p, oc).getByRole('button', { name: /Cargar una factura/ }).click()
    await p.getByLabel('Número de la factura').fill(numero)
    await p.getByLabel('Fecha de emisión').fill('2026-12-20')
    await p.getByLabel('Fecha de vencimiento').fill('2027-01-20')
    await p.getByLabel('Monto de la factura').fill(monto)
    await p.getByRole('button', { name: 'Cargar la factura' }).click()
  }
  await cargar(factura, '1.000,00')
  await expect(p.getByText(`La factura ${factura} quedó registrada`)).toBeVisible()
  await cargar(factura, '100,00')
  await expect(p.getByText('ya tiene cargada una factura con ese número')).toBeVisible()
  await expect(p.getByRole('dialog')).toContainText('240,50')
  await p.screenshot({ path: `${CARPETA}/alta-factura.png` })
  await p.getByLabel('Número de la factura').fill(`${factura}-B`)
  await p.getByLabel('Monto de la factura').fill('240,51')
  await p.getByRole('button', { name: 'Cargar la factura' }).click()
  await expect(p.getByText('Supera lo que queda por facturar')).toBeVisible()
  await p.getByLabel('Monto de la factura').fill('240,50')
  await p.getByRole('button', { name: 'Cargar la factura' }).click()
  await expect(fila(p, oc)).toContainText('Ya se facturó todo lo aprobado')

  await pestana(b.page, 'Facturas de proveedor')
  await masFilas(b.page, 'Estado de la factura')
  await b.page.getByRole('button', { name: `Aprobar la factura ${factura}`, exact: true }).click()
  await b.page.getByRole('button', { name: 'Aprobar la factura', exact: true }).click()
  await expect(b.page.getByText('ya se puede pagar')).toBeVisible()

  const t = await abrirComo(browser, tito, '/contabilidad/compras')
  await masFilas(t.page, 'Estado de la factura')
  await t.page.getByRole('button', { name: `Registrar el pago de la factura ${factura}`, exact: true }).click()
  const pago = t.page.getByRole('dialog')
  await pago.getByLabel('Monto a pagar').fill('1.000,00')
  await pago.getByLabel(/Número de la transferencia|[Cc]omprobante/).first().fill(`T-${marca}`)
  await pago.getByRole('button', { name: /Registrar el pago/ }).click()
  await expect(t.page.getByText('Pago registrado')).toBeVisible()
  const queVe = async (quien: Persona) => ((await bien(quien, 'GET', '/erp/facturas-de-proveedor?limite=100'))['items'] as { numeroFactura: string; estado: string }[]).filter((f) => f.numeroFactura.startsWith(factura)).map((f) => [f.numeroFactura, f.estado]).sort()
  expect(await queVe(ana)).toEqual([[factura, 'PAGADA'], [`${factura}-B`, 'REGISTRADA']])
  expect(await queVe(tito), 'quien paga no lee la que espera aprobación').toEqual([[factura, 'PAGADA']])
  expect([...a.errores, ...b.errores, ...t.errores]).toEqual([])
})
