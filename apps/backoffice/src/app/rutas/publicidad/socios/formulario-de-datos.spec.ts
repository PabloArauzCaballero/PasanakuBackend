import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { FormularioDeDatos } from './formulario-de-datos'
import { SOCIO, errorApi, escribir, expediente, montarCon } from './socios.apoyo'

const BASE = `${GW}/socios/expedientes`
const valorDe = (f: { nativeElement: HTMLElement }, etiqueta: string) =>
  ([...f.nativeElement.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes(etiqueta))!.querySelector('input') as HTMLInputElement).value

/** CU-143 · Los datos del negocio: abrir, corregir con versión y no pisar lo que guardó otra persona. */
describe('FormularioDeDatos · CU-143', () => {
  it('inválido · vacío no envía y marca cada campo obligatorio', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FormularioDeDatos, {})
    boton(f.nativeElement, 'Guardar y seguir')!.click()
    await esperar(f)
    http.expectNone(BASE)
    expect(f.nativeElement.querySelectorAll('[aria-invalid="true"]').length).toBe(5)
  })

  it('aceptado · abre el expediente una sola vez y entrega el resultado; el NIT repetido va a su campo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FormularioDeDatos, {})
    const listo = vi.fn()
    f.componentInstance.listo.subscribe(listo)
    await escribir(f, 'Razón social', 'Panadería Sintética SRL')
    await escribir(f, 'NIT', '1234567')
    await escribir(f, 'Matrícula', 'SEP-0001')
    await escribir(f, 'Domicilio legal', 'Calle Ficticia 123')
    await escribir(f, 'Correo de contacto', 'contacto@ejemplo.invalid')
    boton(f.nativeElement, 'Guardar y seguir')!.click()
    boton(f.nativeElement, 'Guardar y seguir')!.click()
    await esperar(f)
    const p = http.expectOne(BASE)
    expect(p.request.body).toEqual({ razonSocial: 'Panadería Sintética SRL', nit: '1234567', matriculaSeprec: 'SEP-0001', domicilioLegal: 'Calle Ficticia 123', rubro: null, emailContacto: 'contacto@ejemplo.invalid', telefonoContacto: null })
    p.flush(errorApi('AP-CU143-01'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect([...f.nativeElement.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('NIT'))!.textContent).toContain('ya están registrados')
    expect(valorDe(f, 'Razón social')).toBe('Panadería Sintética SRL')
    await escribir(f, 'NIT', '7654321')
    boton(f.nativeElement, 'Guardar y seguir')!.click()
    await esperar(f)
    http.expectOne(BASE).flush(expediente(), { status: 201, statusText: 'x' })
    await esperar(f)
    expect(listo).toHaveBeenCalledOnce()
  })

  it('límite · otra persona guardó antes: no pisa, conserva lo escrito, dice qué cambió y recién entonces guarda con la versión nueva', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FormularioDeDatos, { expediente: expediente() })
    const recargar = vi.fn()
    f.componentInstance.recargar.subscribe(recargar)
    await escribir(f, 'Rubro', 'Panadería')
    boton(f.nativeElement, 'Guardar cambios')!.click()
    await esperar(f)
    const primero = http.expectOne(`${BASE}/${SOCIO}`)
    expect(primero.request.method).toBe('PATCH')
    expect(primero.request.body.version).toBe(3)
    primero.flush(errorApi('AP-CU143-13'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Otra persona cambió este expediente')
    boton(f.nativeElement, 'Ver lo último')!.click()
    expect(recargar).toHaveBeenCalledOnce()
    f.componentRef.setInput('expediente', expediente({ version: 4, domicilioLegal: 'Avenida Nueva 9' }))
    await esperar(f)
    expect(texto(f)).toContain('Domicilio legal: ahora dice «Avenida Nueva 9»')
    expect(valorDe(f, 'Rubro')).toBe('Panadería')
    boton(f.nativeElement, 'Guardar cambios')!.click()
    await esperar(f)
    expect(http.expectOne(`${BASE}/${SOCIO}`).request.body.version).toBe(4)
  })
})
