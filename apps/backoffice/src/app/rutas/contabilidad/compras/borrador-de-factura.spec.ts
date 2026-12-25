import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { describe, expect, it, vi } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { configurarListado, esperar, GW, textoDe } from '../listado/listado.apoyo'
import { COMPRAS, control, enviar, escribir, llenarFactura, orden } from './altas.apoyo'
import { BorradoresEnMemoria } from './borrador-de-factura'
import { NuevaFactura } from './nueva-factura'

/** CU-103 · lo escrito de una factura sigue al cerrar el formulario, sólo en memoria y sólo para quien lo escribió. */
const entrar = (persona: string | null) => TestBed.inject(Sesion).abrir('t', COMPRAS, 'operador', persona)
async function abrir(ordenCompraId = 'o-1') {
  const f = TestBed.createComponent(NuevaFactura)
  f.componentRef.setInput('orden', orden({ ordenCompraId }))
  document.body.append(f.nativeElement)
  await esperar(f)
  return f
}
const numero = (f: Awaited<ReturnType<typeof abrir>>) => control(f, 'Número de la factura').value

describe('Borrador de la factura', () => {
  it('aceptado · al volver, lo escrito sigue y se dice; empezar de cero lo borra', async () => {
    configurarListado(COMPRAS)
    entrar('ana')
    const f = await abrir()
    llenarFactura(f, '10,00')
    await esperar(f)
    expect(textoDe(f)).toContain('Si cerrás este formulario')
    f.destroy()

    const otra = await abrir()
    expect(numero(otra)).toBe('F-7')
    expect(control(otra, 'Fecha de emisión').value).toBe('2026-12-20')
    expect(textoDe(otra)).toContain('Recuperamos lo que habías escrito')
    expect(await axe(otra.nativeElement)).toHaveNoViolations()
    await enviar(otra, 'Empezar de cero')
    expect(numero(otra)).toBe('')
    otra.destroy()
    expect(numero(await abrir())).toBe('')
  })

  it('límite · otra orden no lo muestra; si entra otra persona, se borra también para la primera', async () => {
    configurarListado(COMPRAS)
    entrar('ana')
    const f = await abrir()
    llenarFactura(f, '10,00')
    await esperar(f)
    f.destroy()
    expect(numero(await abrir('o-2'))).toBe('')
    entrar('bruno')
    expect(numero(await abrir())).toBe('')
    entrar('ana')
    expect(numero(await abrir())).toBe('')
  })

  it('límite · al cerrar la sesión se borra, sin esperar a que alguien abra el formulario', async () => {
    configurarListado(COMPRAS)
    entrar('ana')
    const f = await abrir()
    llenarFactura(f, '10,00')
    await esperar(f)
    f.destroy()
    const memoria = TestBed.inject(BorradoresEnMemoria).de('ana')
    expect(memoria.size).toBe(1)
    TestBed.inject(Sesion).cerrar()
    TestBed.tick()
    expect(memoria.size).toBe(0)
  })

  it('aceptado · con la factura cargada se borra; si el servidor la rechaza, sigue', async () => {
    const http = configurarListado(COMPRAS)
    entrar('ana')
    const f = await abrir()
    llenarFactura(f, '10,00')
    await enviar(f, 'Cargar la factura')
    http.expectOne(`${GW}/erp/facturas-de-proveedor`).flush({ codigo: 'AP-CU103-03' }, { status: 422, statusText: 'x' })
    await esperar(f)
    f.destroy()
    const otra = await abrir()
    expect(numero(otra)).toBe('F-7')
    escribir(otra, 'Número de la factura', 'F-8')
    await enviar(otra, 'Cargar la factura')
    http.expectOne(`${GW}/erp/facturas-de-proveedor`).flush({}, { status: 201, statusText: 'x' })
    await esperar(otra)
    otra.destroy()
    expect(numero(await abrir())).toBe('')
  })

  it('error · sin saber quién es la persona no promete nada y avisa antes de cerrar', async () => {
    configurarListado(COMPRAS)
    entrar(null)
    const f = await abrir()
    const pregunta = vi.spyOn(window, 'confirm').mockReturnValue(false)
    llenarFactura(f, '10,00')
    await esperar(f)
    expect(textoDe(f)).not.toContain('Si cerrás este formulario')
    await enviar(f, 'Cancelar')
    expect(pregunta).toHaveBeenCalledOnce()
    expect(numero(f)).toBe('F-7')
    pregunta.mockRestore()
  })
})
