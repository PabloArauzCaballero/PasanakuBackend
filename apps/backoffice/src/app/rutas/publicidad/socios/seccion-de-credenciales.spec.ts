import { describe, expect, it } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { SeccionDeCredenciales } from './seccion-de-credenciales'
import { SOCIO, errorApi, escribir, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/${SOCIO}/usuarios`

/** CU-145 · «Enviar credenciales» al primer ADMIN: un pedido por doble clic, 409 AP-CU145-02 explicado, correo interno al campo. */
describe('SeccionDeCredenciales · CU-145', () => {
  it('límite · sin aprobar no ofrece enviar', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO, aprobado: false })
    expect(boton(f.nativeElement, 'Enviar credenciales')).toBeUndefined()
    expect(texto(f)).toContain('cuando el expediente está aprobado')
  })

  it('aceptado · doble clic → UN pedido con rol ADMIN; confirma con el correo enmascarado', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO, aprobado: true })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'ana@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar credenciales')!.click()
    boton(f.nativeElement, 'Enviar credenciales')!.click()
    await esperar(f)
    const pedidos = http.match(URL)
    expect(pedidos.length).toBe(1)
    expect(pedidos[0]!.request.body).toEqual({ correo: 'ana@ejemplo.invalid', nombre: 'Ana Prueba', rol: 'ADMIN' })
    expect(pedidos[0]!.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedidos[0]!.flush({ representanteId: 'r', usuarioId: 'u', nombre: 'Ana P.', correoEnmascarado: 'a***@e***.invalid', rol: 'ADMIN', estado: 'ACTIVO', creadoEn: '2026-12-05T12:00:00Z' })
    await esperar(f)
    expect(texto(f)).toContain('Invitación enviada a a***@e***.invalid.')
  })

  it('inválido · 409 AP-CU145-02 explica qué falta y conserva lo escrito', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO, aprobado: true })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'ana@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar credenciales')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU145-02'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('todavía no tiene su perfil y catálogo inicial listos')
    expect(((f.nativeElement as HTMLElement).querySelectorAll('ap-campo input')[1] as HTMLInputElement).value).toBe('ana@ejemplo.invalid')
  })

  it('inválido · correo mal escrito no envía; AP-CU145-07 va junto al correo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO, aprobado: true })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'no-es-correo')
    boton(f.nativeElement, 'Enviar credenciales')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('Escribí un correo válido.')
    await escribir(f, 'Correo', 'equipo@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar credenciales')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU145-07'), { status: 422, statusText: 'x' })
    await esperar(f)
    const correo = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Correo'))!
    expect(correo.textContent).toContain('equipo interno')
  })
})
