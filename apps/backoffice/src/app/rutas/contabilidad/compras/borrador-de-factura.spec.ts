import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ServicioBorrador } from '../../../nucleo/borrador'
import { Sesion } from '../../../nucleo/sesion'
import { configurarListado, esperar, GW, textoDe } from '../listado/listado.apoyo'
import { COMPRAS, control, enviar, escribir, llenarFactura, orden } from './altas.apoyo'
import { NuevaFactura } from './nueva-factura'

/** CU-103 · el borrador de la factura, con un doble en memoria del navegador: jsdom no trae IndexedDB. El real, en el e2e. */
const disco = new Map<string, unknown>()
const enMemoria = {
  guardar: async (k: string, v: unknown) => void disco.set(k, v),
  leer: async (k: string) => disco.get(k),
  borrar: async (k: string) => void disco.delete(k),
}
const roto = { guardar: () => Promise.reject(new Error('x')), leer: () => Promise.reject(new Error('x')), borrar: () => Promise.reject(new Error('x')) }

async function abrirComo(persona: string, ordenCompraId = 'o-1', servicio: object = enMemoria) {
  TestBed.resetTestingModule()
  TestBed.configureTestingModule({ providers: [{ provide: ServicioBorrador, useValue: servicio }] })
  const http = configurarListado(COMPRAS)
  TestBed.inject(Sesion).abrir('t', COMPRAS, 'operador', persona)
  const f = TestBed.createComponent(NuevaFactura)
  f.componentRef.setInput('orden', orden({ ordenCompraId }))
  document.body.append(f.nativeElement)
  await esperar(f)
  await esperar(f)
  return { http, f }
}
const numero = (f: Awaited<ReturnType<typeof abrirComo>>['f']) => control(f, 'Número de la factura').value

describe('Borrador de la factura', () => {
  beforeEach(() => disco.clear())

  it('aceptado · al volver, lo escrito sigue y se dice; empezar de cero lo borra', async () => {
    const { f } = await abrirComo('ana')
    llenarFactura(f, '10,00')
    await esperar(f)
    await esperar(f)
    expect(textoDe(f)).toContain('Guardado en este navegador')
    f.destroy()

    const { f: otra } = await abrirComo('ana')
    expect(numero(otra)).toBe('F-7')
    expect(control(otra, 'Fecha de emisión').value).toBe('2026-12-20')
    expect(textoDe(otra)).toContain('Recuperamos lo que habías escrito')
    expect(await axe(otra.nativeElement)).toHaveNoViolations()
    await enviar(otra, 'Empezar de cero')
    await esperar(otra)
    expect(numero(otra)).toBe('')
    expect(disco.size).toBe(0)
  })

  it('límite · ni otra persona ni otra orden recuperan ese borrador', async () => {
    const { f } = await abrirComo('ana')
    llenarFactura(f, '10,00')
    await esperar(f)
    await esperar(f)
    f.destroy()
    expect(numero((await abrirComo('bruno')).f)).toBe('')
    expect(numero((await abrirComo('ana', 'o-2')).f)).toBe('')
  })

  it('aceptado · con la factura cargada el borrador se borra; si el servidor la rechaza, sigue', async () => {
    const { http, f } = await abrirComo('ana')
    llenarFactura(f, '10,00')
    await enviar(f, 'Cargar la factura')
    http.expectOne(`${GW}/erp/facturas-de-proveedor`).flush({ codigo: 'AP-CU103-03' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(disco.size).toBe(1)
    escribir(f, 'Número de la factura', 'F-8')
    await enviar(f, 'Cargar la factura')
    http.expectOne(`${GW}/erp/facturas-de-proveedor`).flush({}, { status: 201, statusText: 'x' })
    await esperar(f)
    expect(disco.size).toBe(0)
  })

  it('error · si el navegador no deja guardar, no promete nada y avisa antes de cerrar', async () => {
    const { f } = await abrirComo('ana', 'o-1', roto)
    const pregunta = vi.spyOn(window, 'confirm').mockReturnValue(false)
    llenarFactura(f, '10,00')
    await esperar(f)
    expect(textoDe(f)).not.toContain('Guardado en este navegador')
    await enviar(f, 'Cancelar')
    expect(pregunta).toHaveBeenCalledOnce()
    expect(numero(f)).toBe('F-7')
    pregunta.mockRestore()
  })
})
