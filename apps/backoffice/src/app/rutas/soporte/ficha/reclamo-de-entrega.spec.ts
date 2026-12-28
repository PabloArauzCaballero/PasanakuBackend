import { describe, expect, it } from 'vitest'
import { boton, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { contestarFicha, mio, T, ticket } from '../soporte.apoyo'
import { abrir, contestarRefresco, escribir } from './ficha.apoyo'

const reclamo = (p: Record<string, unknown> = {}) => ({
  reclamoId: '00000000-0000-4000-8000-0000000000d1', socioId: '00000000-0000-4000-8000-0000000000d2', motivo: 'Se lo dejé en la puerta y no me mostró el código',
  monto: '150.00', moneda: 'BOB', estado: 'ESPERANDO_CLIENTE', venceRespuestaEn: '2099-01-01T13:00:00Z', ...p,
})
const RUTA = `${T}/reclamo-de-entrega/resolucion`
const CONFIRMA = `${T}/reclamo-de-entrega/confirmacion`
const propuesta = (p: Record<string, unknown> = {}) => ({
  resolucion: 'NEGOCIO', motivo: 'Las fotos muestran la entrega.', esMia: false, propuestaEn: '2026-12-22T14:00:00Z', ...p,
})
const tarjeta = () => document.querySelector('ap-reclamo-de-entrega')!
const dialogo = () => document.querySelector('ap-dialogo-de-acto')!

describe('Reclamo de entrega en la ficha (CU-162)', () => {
  it('correcto · el cliente contestó: se propone con motivo, una vez, y la ficha muestra cómo terminó', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio({ reclamoDeEntrega: reclamo({ estado: 'EN_REVISION', respondidoEn: '2026-12-22T13:00:00Z' }) }))
    await esperar(f)
    expect(tarjeta().textContent).toContain('Bs 150,00')
    expect(tarjeta().textContent).toContain('Se lo dejé en la puerta')
    // Con el reclamo abierto el ticket no se pausa ni se resuelve por otro lado.
    for (const b of ['Resolver', 'Esperar a la persona']) expect(boton(document.querySelector('ap-cabecera-de-pagina')!, b)).toBeFalsy()

    boton(tarjeta(), 'A favor del negocio')!.click()
    await esperar(f)
    expect(dialogo().textContent).toContain('Todavía no se mueve dinero')
    await escribir(f, 'Por qué se decide así', 'corto')
    boton(dialogo(), 'Proponer a favor del negocio')!.click()
    await esperar(f)
    expect(dialogo().textContent).toContain('al menos 10 letras')
    http.expectNone(RUTA)

    await escribir(f, 'Por qué se decide así', 'Las fotos muestran la entrega.')
    boton(dialogo(), 'Proponer a favor del negocio')!.click()
    await esperar(f)
    const p = http.expectOne(RUTA)
    expect(p.request.body).toEqual({ resolucion: 'NEGOCIO', motivo: 'Las fotos muestran la entrega.' })
    p.flush(mio())
    await contestarRefresco(http, f, mio({ estado: 'RESUELTO', version: 3, reclamoDeEntrega: reclamo({ estado: 'RESUELTO', resolucion: 'NEGOCIO', terminadoEn: '2026-12-23T13:00:00Z' }) }))
    expect(tarjeta().textContent).toContain('Resuelto a favor del negocio')
    expect(boton(tarjeta(), 'A favor del cliente')).toBeFalsy()
  })

  it('límite · mientras el cliente tiene plazo solo se puede decidir a su favor; vencido, cualquiera de las dos', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio({ reclamoDeEntrega: reclamo() }), [])
    await esperar(f)
    expect(texto(f)).toContain('Todavía nadie escribió.')
    expect(tarjeta().textContent).toContain('El cliente todavía puede contestar.')
    expect(boton(tarjeta(), 'A favor del negocio')!.disabled).toBe(true)
    expect(boton(tarjeta(), 'A favor del cliente')!.disabled).toBe(false)
    expect(texto(f)).toContain('Contesta el cliente en')
  })

  it('límite · vencido el plazo sin respuesta, se puede decidir a favor del negocio', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio({ reclamoDeEntrega: reclamo({ venceRespuestaEn: '2020-01-01T13:00:00Z' }) }))
    await esperar(f)
    expect(boton(tarjeta(), 'A favor del negocio')!.disabled).toBe(false)
  })

  it('inválido · sin el ticket a su nombre no decide; un rechazo se explica y conserva lo escrito', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, ticket({ reclamoDeEntrega: reclamo() }))
    await esperar(f)
    expect(tarjeta().textContent).toContain('tiene que estar a tu nombre')
    expect(boton(tarjeta(), 'A favor del cliente')).toBeFalsy()

    boton(f.nativeElement, 'Tomar ticket')!.click()
    await esperar(f)
    http.expectOne(`${T}/toma`).flush(mio())
    await contestarRefresco(http, f, mio({ reclamoDeEntrega: reclamo() }))
    boton(tarjeta(), 'A favor del cliente')!.click()
    await esperar(f)
    await escribir(f, 'Por qué se decide así', 'El negocio no mandó pruebas.')
    boton(dialogo(), 'Proponer a favor del cliente')!.click()
    await esperar(f)
    http.expectOne(RUTA).flush({ codigo: 'AP-CU162-03', mensaje: 'crudo' }, { status: 409, statusText: 'x' })
    await esperar(f)
    expect(dialogo().textContent).toContain('lo tiene que resolver otra persona')
    expect(dialogo().textContent).not.toContain('crudo')
    expect(dialogo().querySelector('textarea')!.value).toBe('El negocio no mandó pruebas.')
  })

  it('correcto · otra persona con permiso ve la propuesta y la confirma', async () => {
    const { http, f } = await abrir(['TICKET_ATENDER', 'RECLAMO_DE_ENTREGA_CONFIRMAR'])
    contestarFicha(http, ticket({ reclamoDeEntrega: reclamo(), propuestaDeResolucion: propuesta() }))
    await esperar(f)
    expect(tarjeta().textContent).toContain('Las fotos muestran la entrega.')
    boton(tarjeta(), 'Confirmar')!.click()
    await esperar(f)
    http.expectNone(CONFIRMA)
    boton(dialogo(), 'Confirmar la decisión')!.click()
    await esperar(f)
    // Sin segundo factor no sale nada.
    expect(dialogo().textContent).toContain('6 dígitos de tu segundo factor.')
    http.expectNone(CONFIRMA)

    const otp = dialogo().querySelector<HTMLInputElement>('ap-campo-otp input')!
    otp.value = '123456'
    otp.dispatchEvent(new Event('input'))
    await esperar(f)
    boton(dialogo(), 'Confirmar la decisión')!.click()
    await esperar(f)
    const desafio = http.expectOne((r) => r.url.endsWith('/sesiones/desafios'))
    expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-conversaciones', acto: 'CONFIRMAR_RECLAMO_DE_ENTREGA', recurso: reclamo().reclamoId, monto: '150.00', moneda: 'BOB' })
    desafio.flush({ desafioId: 'd1', expiraEn: '2099-01-01T00:00:00Z', tipoDeFactor: 'TOTP' })
    await esperar(f)
    http.expectOne((r) => r.url.endsWith('/sesiones/desafios/d1/verificacion')).flush({ evidencia: 'firmada' })
    await esperar(f)
    const p = http.expectOne(CONFIRMA)
    expect(p.request.body).toEqual({ decision: 'CONFIRMAR', resolucion: 'NEGOCIO', evidenciaMfa: 'firmada' })
    p.flush(mio())
  })

  it('inválido · quien propuso no confirma, y sin permiso de autorizar tampoco', async () => {
    const uno = await abrir(['TICKET_ATENDER', 'RECLAMO_DE_ENTREGA_CONFIRMAR'])
    contestarFicha(uno.http, mio({ reclamoDeEntrega: reclamo(), propuestaDeResolucion: propuesta({ esMia: true }) }))
    await esperar(uno.f)
    expect(boton(tarjeta(), 'Confirmar')).toBeFalsy()
  })

  it('inválido · un agente sin permiso de autorizar no ve cómo confirmar', async () => {
    const { http, f } = await abrir(['TICKET_ATENDER'])
    contestarFicha(http, mio({ reclamoDeEntrega: reclamo(), propuestaDeResolucion: propuesta() }))
    await esperar(f)
    expect(boton(tarjeta(), 'Confirmar')).toBeFalsy()
    expect(boton(tarjeta(), 'Rechazar')).toBeFalsy()
  })

  it('límite · quien solo confirma lee la ficha y decide: no responde, no toma ni marca leído', async () => {
    const { http, f } = await abrir(['RECLAMO_DE_ENTREGA_CONFIRMAR'])
    contestarFicha(http, ticket({ reclamoDeEntrega: reclamo(), propuestaDeResolucion: propuesta() }))
    await esperar(f)
    expect(boton(tarjeta(), 'Confirmar')).toBeTruthy()
    expect(boton(f.nativeElement, 'Tomar ticket')).toBeFalsy()
    expect(boton(f.nativeElement, 'Reasignar')).toBeFalsy()
    expect(texto(f)).toContain('responder es de quien lo atiende')
    expect(f.nativeElement.querySelector('ap-redactor-de-soporte')).toBeNull()
    http.expectNone((r) => r.url.endsWith('/lectura'))
  })

  it('inválido · autorizar reversos no alcanza para confirmar', async () => {
    const { http, f } = await abrir(['TICKET_ATENDER', 'REVERSO_AUTORIZAR'])
    contestarFicha(http, mio({ reclamoDeEntrega: reclamo(), propuestaDeResolucion: propuesta() }))
    await esperar(f)
    expect(boton(tarjeta(), 'Confirmar')).toBeFalsy()
  })
})
