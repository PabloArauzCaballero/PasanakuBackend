import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { esperar, GW, textoDe } from '../listado/listado.apoyo'
import { abrir, control, enviar, escribir, llenarFactura, orden } from './altas.apoyo'
import { NuevaFactura } from './nueva-factura'

/** CU-103 · centro de costo y cuenta de gasto al cargar una factura, contra un doble del gateway (regla 65). */
const opciones = (http: HttpTestingController, p: object = {}) =>
  http.expectOne(`${GW}/erp/opciones-de-gasto`).flush({ centros: [{ id: 'c-9', codigo: 'CC-9', nombre: 'Comercial' }], cuentas: [{ id: 'g-1', codigo: '5.3.02', nombre: 'Gastos generales' }], cuentasDisponibles: true, ...p })

describe('ElegirGasto', () => {
  it('aceptado · el centro de la orden no se cambia, y la cuenta de gasto elegida viaja', async () => {
    const { http, f } = await abrir(NuevaFactura, { orden: orden() })
    opciones(http)
    await esperar(f)
    expect(textoDe(f)).toContain('Operaciones, el de la orden')
    llenarFactura(f, '10,00')
    escribir(f, 'Cuenta de gasto (opcional)', 'g-1')
    await enviar(f, 'Cargar la factura')
    expect(http.expectOne(`${GW}/erp/facturas-de-proveedor`).request.body).toMatchObject({ centroCostoId: 'c-1', cuentaGastoId: 'g-1' })
  })

  it('límite · orden sin centro: se elige; el libro sin contestar no impide cargarla', async () => {
    const { http, f } = await abrir(NuevaFactura, { orden: orden({ centroCostoId: null, centroCostoNombre: null }) })
    opciones(http, { cuentas: [], cuentasDisponibles: false })
    await esperar(f)
    expect(control(f, 'Cuenta de gasto (opcional)').disabled).toBe(true)
    expect(textoDe(f)).toContain('El libro contable no contestó')
    llenarFactura(f, '10,00')
    escribir(f, 'Centro de costo (opcional)', 'c-9')
    await enviar(f, 'Cargar la factura')
    const cuerpo = http.expectOne(`${GW}/erp/facturas-de-proveedor`).request.body as object
    expect(cuerpo).toMatchObject({ centroCostoId: 'c-9' })
    expect(cuerpo).not.toHaveProperty('cuentaGastoId')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('error · sin las opciones, lo dice, ofrece reintentar y la factura se puede cargar', async () => {
    const { http, f } = await abrir(NuevaFactura, { orden: orden({ centroCostoId: null, centroCostoNombre: null }) })
    http.expectOne(`${GW}/erp/opciones-de-gasto`).flush({}, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(textoDe(f)).toContain('Podés seguir sin elegirlos')
    llenarFactura(f, '10,00')
    await enviar(f, 'Cargar la factura')
    expect(http.expectOne(`${GW}/erp/facturas-de-proveedor`).request.body).not.toHaveProperty('centroCostoId')
  })

  it('límite · el IVA es opcional y viaja como lo dice la factura; igual al total no se envía', async () => {
    const { http, f } = await abrir(NuevaFactura, { orden: orden() })
    opciones(http)
    await esperar(f)
    llenarFactura(f, '10,00')
    escribir(f, 'IVA que dice la factura (opcional)', '10,00')
    await enviar(f, 'Cargar la factura')
    http.expectNone(`${GW}/erp/facturas-de-proveedor`)
    expect(textoDe(f)).toContain('Copialo de la factura')
    escribir(f, 'IVA que dice la factura (opcional)', '1,15')
    await enviar(f, 'Cargar la factura')
    expect(http.expectOne(`${GW}/erp/facturas-de-proveedor`).request.body).toMatchObject({ monto: '10.00', ivaDeclarado: '1.15' })
  })
})
