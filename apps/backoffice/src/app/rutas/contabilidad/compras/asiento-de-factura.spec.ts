import type { ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import { configurarListado, esperar, GW, montarListado } from '../listado/listado.apoyo'
import { TablaDeFacturas } from './tabla-de-facturas'

/** H2.S3.M5 · la ficha de una factura con su asiento, abierta desde su fila (gateway doble declarado, regla 65). */
const URL_ = `${GW}/erp/facturas-de-proveedor?limite=10`
const COMPRAS = 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'
const LIBRO = 'CONTABILIDAD_LIBRO_LEER'
const factura = (p: Partial<FacturaDeProveedor>): FacturaDeProveedor => ({
  facturaProveedorId: 'f-1', numeroFactura: 'F-0009', terceroComercialId: 't-1', terceroRazonSocial: 'Proveedor Andino SRL', ordenCompraId: 'o-1',
  fechaEmision: '2026-09-02', fechaVencimiento: '2099-10-02', estado: 'APROBADA', monto: { monto: '800.00', moneda: 'BOB' },
  montoPagado: { monto: '0.00', moneda: 'BOB' }, saldoPendiente: { monto: '800.00', moneda: 'BOB' }, aprobadaPorLaSesion: false, asientoContableId: null, ...p,
})

async function abrirFicha(permisos: string[], p: Partial<FacturaDeProveedor>) {
  const http = configurarListado(permisos)
  const f: ComponentFixture<TablaDeFacturas> = await montarListado(http, TablaDeFacturas, URL_, { cuerpo: { items: [factura(p)] } })
  document.body.append(f.nativeElement)
  Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find((b) => b.textContent?.includes('Ficha'))!.click()
  await esperar(f)
  const ficha = f.nativeElement.querySelector('ap-asiento-de-factura') as HTMLElement
  const enlace = () => ficha.querySelector('a')
  return { f, ficha, enlace }
}

describe('Ficha de la factura con su asiento', () => {
  it('sin asiento · lo dice y no ofrece un enlace', async () => {
    const { ficha, enlace } = await abrirFicha([COMPRAS, LIBRO], {})
    expect(ficha.textContent).toContain('Todavía sin asiento')
    expect(ficha.textContent).toContain('Proveedor Andino SRL')
    expect(enlace()).toBeNull()
  })

  it('con asiento · enlaza al asiento de esa factura, sin faltas de accesibilidad', async () => {
    const { ficha, enlace } = await abrirFicha([COMPRAS, LIBRO], { asientoContableId: 'as-7' })
    expect(enlace()!.getAttribute('href')).toBe('/contabilidad/asientos/as-7')
    expect(ficha.textContent).not.toContain('Todavía sin asiento')
    expect((await axe(ficha)).violations).toEqual([])
  })

  it('sin el permiso del libro · dice que está asentada y no manda a una pantalla que no puede abrir', async () => {
    const { ficha, enlace } = await abrirFicha([COMPRAS], { asientoContableId: 'as-7' })
    expect(ficha.textContent).toContain('permiso de leer el libro')
    expect(enlace()).toBeNull()
  })

  it('anulada sin contra-asiento · conserva el asiento y avisa lo que falta; se cierra y vuelve a la lista', async () => {
    const { f, ficha, enlace } = await abrirFicha([COMPRAS, LIBRO], { estado: 'ANULADA', asientoContableId: 'as-7', anulacionSinAsentar: true })
    expect(enlace()).not.toBeNull()
    expect(ficha.textContent).toContain('todavía no tiene su contra-asiento')
    ;(document.querySelector('ap-cajon-lateral button') as HTMLButtonElement).click()
    await esperar(f)
    expect(f.nativeElement.querySelector('ap-asiento-de-factura')).toBeNull()
  })
})
