import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import type { CuentaDeProveedor } from '../dominio/cu102-cuentas'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { control, enviar, errorDe, escribir } from './altas.apoyo'
import { CuentasDeProveedor } from './cuentas-de-proveedor'
import { TablaDeProveedores } from './tabla-de-proveedores'

/** CU-102 · la cuenta bancaria de un proveedor, contra un doble del gateway (regla 65). Datos sintéticos. */
const RUTA = `${GW}/erp/terceros/t-1/cuentas`
const COMPRAS = 'CONTABILIDAD_ERP_COMPRAS'
const cuenta = (p: Partial<CuentaDeProveedor> = {}): CuentaDeProveedor => ({ cuentaId: 'c-1', entidadFinanciera: 'Banco de Prueba', tipoCuenta: 'AHORRO', numeroEnmascarado: '****7777', moneda: 'BOB', motivo: 'Alta', estado: 'PENDIENTE', propuestaEn: '2026-12-27T12:00:00Z', propuestaPorLaSesion: false, ...p })
const boton = (texto: string) => Array.from(document.querySelectorAll('button')).filter((b) => b.textContent?.trim() === texto).at(-1) as HTMLButtonElement | undefined

async function abrir(permiso: string, items: CuentaDeProveedor[]) {
  document.body.innerHTML = ''
  const http = configurarListado([permiso])
  const f = await montarListado(http, CuentasDeProveedor, RUTA, { cuerpo: { items } }, { terceroId: 't-1', nombre: 'Imprenta Sur' })
  document.body.append(f.nativeElement)
  return { http, f }
}

describe('Cuenta bancaria de un proveedor', () => {
  it('aceptado · se propone sin espacios ni guiones, y dice que falta otra persona', async () => {
    const { http, f } = await abrir(COMPRAS, [])
    expect(textoDe(f)).toContain('Todavía no tiene una cuenta cargada')
    await enviar(f, 'Cargar su cuenta')
    escribir(f, 'Banco o entidad', ' Banco de Prueba ')
    escribir(f, 'Tipo de cuenta', 'AHORRO')
    escribir(f, 'Número de cuenta', '1000-9998 887777')
    escribir(f, 'Motivo', 'Alta de la cuenta')
    await enviar(f, 'Proponer la cuenta')
    const pedido = http.expectOne((r) => r.method === 'POST' && r.url === RUTA)
    expect(pedido.request.body).toEqual({ entidadFinanciera: 'Banco de Prueba', tipoCuenta: 'AHORRO', numeroCuenta: '10009998887777', moneda: 'BOB', motivo: 'Alta de la cuenta' })
    pedido.flush({ cuentaId: 'c-1' })
    await esperar(f)
    http.expectOne(RUTA).flush({ items: [cuenta({ propuestaPorLaSesion: true })] })
    await esperar(f)
    expect(textoDe(f)).toContain('La propusiste vos: la confirma otra persona')
    expect(textoDe(f)).toContain('****7777')
    expect(textoDe(f)).not.toContain('10009998887777')
    expect(boton('Confirmar')).toBeUndefined()
    expect(boton('Retirar')).toBeDefined()
    expect(boton('Proponer otra cuenta')).toBeUndefined()
  })

  it('inválido · un número corto o vacío no se envía, y el error está junto a su campo', async () => {
    const { http, f } = await abrir(COMPRAS, [])
    await enviar(f, 'Cargar su cuenta')
    escribir(f, 'Número de cuenta', '12345')
    await enviar(f, 'Proponer la cuenta')
    http.expectNone((r) => r.method === 'POST')
    expect(errorDe(f, 'Número de cuenta')).toContain('entre 6 y 20')
    expect(errorDe(f, 'Banco o entidad')).toContain('nombre del banco')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('aceptado · otra persona la confirma, con aviso de la espera, y se ve desde cuándo se paga', async () => {
    const { http, f } = await abrir(COMPRAS, [cuenta(), cuenta({ cuentaId: 'c-0', estado: 'VIGENTE', numeroEnmascarado: '****1111' })])
    boton('Confirmar')!.click()
    await esperar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(textoDe(f)).toContain('por un medio que ya conocías')
    await enviar(f, 'Confirmar la cuenta')
    http.expectNone((r) => r.method === 'POST')
    expect(errorDe(f, 'Número de cuenta completo')).toContain('entre 6 y 20')
    escribir(f, 'Número de cuenta completo', '1000-9998 887777')
    await enviar(f, 'Confirmar la cuenta')
    const pedido = http.expectOne(`${RUTA}/c-1/resolucion`)
    expect(pedido.request.body).toEqual({ resultado: 'CONFIRMADA', numeroCuenta: '10009998887777' })
    pedido.flush(null)
    await esperar(f)
    http.expectOne(RUTA).flush({ items: [cuenta({ estado: 'EN_ESPERA', pagableDesde: '2026-12-28T12:00:00Z' }), cuenta({ cuentaId: 'c-0', estado: 'REEMPLAZADA' })] })
    await esperar(f)
    expect(textoDe(f)).toContain('No se le paga hasta el')
    expect(textoDe(f)).toContain('Reemplazada')
  })

  it('inválido · si el número no coincide, el error queda junto al campo y lo escrito no se pierde', async () => {
    const { http, f } = await abrir(COMPRAS, [cuenta()])
    boton('Confirmar')!.click()
    await esperar(f)
    escribir(f, 'Número de cuenta completo', '10009998887778')
    await enviar(f, 'Confirmar la cuenta')
    http.expectOne(`${RUTA}/c-1/resolucion`).flush({ codigo: 'AP-CU102-15', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(errorDe(f, 'Número de cuenta completo')).toContain('no es el de la cuenta propuesta')
    expect(control(f, 'Número de cuenta completo').value).toBe('10009998887778')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('error · si el servidor la rechaza lo dice y vuelve a leer', async () => {
    const { http, f } = await abrir(COMPRAS, [cuenta()])
    boton('Descartar')!.click()
    http.expectOne(`${RUTA}/c-1/resolucion`).flush({ codigo: 'AP-CU102-13', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await esperar(f)
    http.expectOne(RUTA).flush({ items: [cuenta({ estado: 'DESCARTADA' })] })
    await esperar(f)
    expect(textoDe(f)).toContain('ya se respondió')
    expect(textoDe(f)).not.toContain('interno')
  })

  it('límite · quien paga la ve y no la cambia', async () => {
    const { f } = await abrir('CONTABILIDAD_ERP_PAGAR', [cuenta()])
    expect(textoDe(f)).toContain('Por confirmar')
    for (const texto of ['Confirmar', 'Descartar', 'Proponer otra cuenta']) expect(boton(texto)).toBeUndefined()
  })

  it('aceptado · se abre desde la lista de proveedores', async () => {
    document.body.innerHTML = ''
    const http = configurarListado([COMPRAS])
    const proveedor = { terceroId: 't-1', razonSocial: 'Imprenta Sur', documentoFinal: '304', estado: 'ACTIVO', sinAutor: false, creadoEn: '2026-12-20T14:00:00Z' }
    const f = await montarListado(http, TablaDeProveedores, `${GW}/erp/proveedores?limite=10`, { cuerpo: { items: [proveedor] } })
    ;(f.nativeElement.querySelector('button[aria-label="Cuenta bancaria de Imprenta Sur"]') as HTMLButtonElement).click()
    await esperar(f)
    http.expectOne(RUTA).flush({ items: [cuenta({ estado: 'VIGENTE' })] })
    await esperar(f)
    expect(textoDe(f)).toContain('Banco de Prueba')
  })
})
