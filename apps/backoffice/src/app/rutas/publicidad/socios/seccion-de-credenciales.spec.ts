import { describe, expect, it } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { SeccionDeCredenciales } from './seccion-de-credenciales'
import { SOCIO, errorApi, escribir, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/${SOCIO}/usuarios`

/** CU-145 · La invitación a quien administra el negocio: un pedido por doble clic, 409 AP-CU145-02 explicado, correo interno al campo. */
describe('SeccionDeCredenciales · CU-145', () => {
  it('aceptado · doble clic → UN pedido con rol ADMIN; confirma con el correo enmascarado', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'ana@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    boton(f.nativeElement, 'Enviar invitación')!.click()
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
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'ana@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU145-02'), { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('todavía no tiene un paquete habilitado')
    expect(((f.nativeElement as HTMLElement).querySelectorAll('ap-campo input')[1] as HTMLInputElement).value).toBe('ana@ejemplo.invalid')
  })

  it('inválido · correo mal escrito no envía; AP-CU145-07 va junto al correo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'no-es-correo')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('Escribí un correo válido.')
    await escribir(f, 'Correo', 'equipo@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU145-07'), { status: 422, statusText: 'x' })
    await esperar(f)
    const correo = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Correo'))!
    expect(correo.textContent).toContain('equipo interno')
  })

  it('límite · el correo no tiene cuenta (AP-CU145-09): recién ahí pide teléfono y nacimiento, y reintenta con todo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO })
    expect(texto(f)).not.toContain('Fecha de nacimiento')
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'ana@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU145-09'), { status: 422, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('todavía no tiene cuenta')
    await escribir(f, 'Teléfono', '70000000')
    await escribir(f, 'Fecha de nacimiento', '2015-01-01')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('con el código de país')
    expect(texto(f)).toContain('mayor de 18')
    await escribir(f, 'Teléfono', '+591 70000000')
    await escribir(f, 'Fecha de nacimiento', '1990-01-01')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    const p = http.expectOne(URL)
    expect(p.request.body).toEqual({ correo: 'ana@ejemplo.invalid', nombre: 'Ana Prueba', rol: 'ADMIN', telefono: '+59170000000', fechaNacimiento: '1990-01-01' })
    p.flush(errorApi('AP-CU145-10'), { status: 422, statusText: 'x' })
    await esperar(f)
    // Sin señalar el teléfono: decirlo revelaría que esa persona ya tiene cuenta.
    expect(texto(f)).toContain('No pudimos abrir la cuenta con esos datos')
    const telefono = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Teléfono'))!
    expect(telefono.textContent).not.toContain('No pudimos')
  })

  it('límite · quien ya entraba con su segundo factor: se dice que usa su clave de siempre, no que mire un enlace', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCredenciales, { socioId: SOCIO })
    await escribir(f, 'Nombre', 'Ana Prueba')
    await escribir(f, 'Correo', 'ana@ejemplo.invalid')
    boton(f.nativeElement, 'Enviar invitación')!.click()
    await esperar(f)
    http.expectOne(URL).flush({ representanteId: 'r', usuarioId: 'u', nombre: 'Ana P.', rol: 'ADMIN', estado: 'ACTIVO', creadoEn: '2026-12-05T12:00:00Z', invitacionEnviada: false })
    await esperar(f)
    expect(texto(f)).toContain('entra con su clave de siempre')
  })
})
