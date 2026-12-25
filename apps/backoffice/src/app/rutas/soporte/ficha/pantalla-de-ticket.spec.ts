import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, elegir, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { A, BETO, configurar, contestarFicha, evento, ID, mensaje, mio, nota, SocketDePrueba, T, ticket, YO } from '../soporte.apoyo'
import { PantallaDeTicket } from './pantalla-de-ticket'

type F = ComponentFixture<PantallaDeTicket>
async function abrir(permisos?: string[]): Promise<{ http: HttpTestingController; f: F }> {
  const http = configurar(permisos)
  const f = TestBed.createComponent(PantallaDeTicket)
  f.componentRef.setInput('ticketId', ID)
  await esperar(f)
  return { http, f }
}
async function escribir(f: F, etiqueta: string, valor: string): Promise<HTMLTextAreaElement> {
  const caja = [...document.querySelectorAll('ap-area-de-texto')].find((a) => a.textContent?.includes(etiqueta))!
  const area = caja.querySelector('textarea')!
  area.value = valor
  area.dispatchEvent(new Event('input'))
  await esperar(f)
  return area
}
/** Tras un acto la ficha pide lo nuevo: primero el hilo y después el resto. */
async function contestarRefresco(http: HttpTestingController, f: F, ...x: Parameters<typeof contestarFicha> extends [unknown, ...infer R] ? R : never): Promise<void> {
  const [t, m = [], n = [], h = [evento(1, {})]] = x
  await esperar(f)
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/mensajes`).flush({ elementos: m, hayAnteriores: false, hayPosteriores: false })
  await esperar(f)
  http.expectOne((r) => r.method === 'GET' && r.url === T).flush(t)
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/notas`).flush({ elementos: n })
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/historial`).flush({ elementos: h })
  await esperar(f)
}

describe('PantallaDeTicket · CU-161', () => {
  it('correcto · sin tomar: se lee todo, no se puede responder y se ofrece tomarlo', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, ticket(), undefined, [nota('Ojo: llamó dos veces')])
    await esperar(f)
    expect(texto(f)).toContain('Tomá el ticket para poder responder.')
    expect(boton(f.nativeElement, 'Enviar a la persona')).toBeUndefined()
    expect(f.nativeElement.querySelector('ap-hilo-del-ticket')!.textContent).not.toContain('Ojo: llamó dos veces')
    expect(f.nativeElement.querySelector('[role=log]')!.getAttribute('aria-label')).toBe('Conversación con la persona')
    expect(texto(f)).not.toContain('Abrir la ficha de la persona')
    expect(await axe(f.nativeElement)).toHaveNoViolations()

    boton(f.nativeElement, 'Tomar ticket')!.click()
    await esperar(f)
    http.expectOne(`${T}/toma`).flush(mio())
    await contestarRefresco(http, f, mio())
    expect(boton(f.nativeElement, 'Enviar a la persona')).toBeDefined()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · otro lo tomó antes: lo dice, y la ficha se pone al día', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, ticket())
    await esperar(f)
    boton(f.nativeElement, 'Tomar ticket')!.click()
    await esperar(f)
    http.expectOne(`${T}/toma`).flush({ codigo: 'AP-CU161-01', mensaje: 'interno', trazaId: 't' }, { status: 409, statusText: 'x' })
    await contestarRefresco(http, f, ticket({ estado: 'EN_ATENCION', operador: BETO, version: 2 }))
    expect(texto(f)).toContain('Otro operador tomó este ticket recién.')
    expect(texto(f)).toContain('Lo atiende Beto.')
  })

  it('correcto · responder: un fallo conserva lo escrito y el reintento usa el mismo idCliente', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    await esperar(f)
    const area = await escribir(f, 'Tu respuesta a la persona', 'Ya lo estoy mirando')
    boton(f.nativeElement, 'Enviar a la persona')!.click()
    await esperar(f)
    const uno = http.expectOne((r) => r.method === 'POST' && r.url === `${T}/mensajes`)
    uno.flush({}, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(area.value).toBe('Ya lo estoy mirando')
    boton(f.nativeElement, 'Enviar a la persona')!.click()
    await esperar(f)
    const dos = http.expectOne((r) => r.method === 'POST' && r.url === `${T}/mensajes`)
    expect(dos.request.body.idCliente).toBe(uno.request.body.idCliente)
    dos.flush(mensaje(2, 'SOPORTE', 'Ya lo estoy mirando'), { status: 201, statusText: 'x' })
    await contestarRefresco(http, f, mio({ version: 3 }), [mensaje(2, 'SOPORTE', 'Ya lo estoy mirando')])
    expect(area.value).toBe('')
    expect([...f.nativeElement.querySelectorAll('ap-hilo-del-ticket li')]).toHaveLength(2)
  })

  it('una nota va por su propia operación y nunca al hilo de la persona', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    await esperar(f)
    expect(texto(f)).toContain('Solo las ve el equipo. La persona nunca las recibe.')
    await escribir(f, 'Nueva nota interna', 'Revisar con pagos')
    boton(f.nativeElement, 'Guardar nota')!.click()
    await esperar(f)
    http.expectNone((r) => r.method === 'POST' && r.url === `${T}/mensajes`)
    http.expectOne((r) => r.method === 'POST' && r.url === `${T}/notas`).flush(nota('Revisar con pagos'), { status: 201, statusText: 'x' })
    await contestarRefresco(http, f, mio({ version: 3 }), [], [nota('Revisar con pagos')])
    expect(f.nativeElement.querySelector('ap-panel-interno')!.textContent).toContain('Revisar con pagos')
    expect(f.nativeElement.querySelector('ap-hilo-del-ticket')!.textContent).not.toContain('Revisar con pagos')
  })

  it('resolver exige el mensaje; reasignar exige a quién y motivo', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    await esperar(f)
    boton(f.nativeElement, 'Resolver')!.click()
    await esperar(f)
    const dialogo = () => document.querySelector('ap-dialogo-de-acto')!
    boton(dialogo(), 'Resolver')!.click()
    await esperar(f)
    expect(dialogo().textContent).toContain('Contale a la persona cómo se resolvió.')
    http.expectNone(`${T}/estado`)
    await escribir(f, 'Qué le decimos a la persona', 'Tu pago ya figura.')
    boton(dialogo(), 'Resolver')!.click()
    await esperar(f)
    const p = http.expectOne(`${T}/estado`)
    expect(p.request.body).toEqual({ estado: 'RESUELTO', mensaje: 'Tu pago ya figura.' })
    p.flush({ codigo: 'AP-CU161-04', mensaje: 'x' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(dialogo().querySelector('textarea')!.value).toBe('Tu pago ya figura.')
    boton(dialogo(), 'Cancelar')!.click()
    await esperar(f)

    boton(f.nativeElement, 'Reasignar')!.click()
    await esperar(f)
    http.expectOne(`${A}/operadores`).flush({ elementos: [YO, BETO] })
    await esperar(f)
    boton(dialogo(), 'Reasignar')!.click()
    await esperar(f)
    expect(dialogo().textContent).toContain('Elegí a quién se lo pasás.')
    await elegir(f, 'A quién', BETO.operadorId)
    await escribir(f, 'Motivo', 'Cambio de turno')
    boton(dialogo(), 'Reasignar')!.click()
    await esperar(f)
    expect(http.expectOne(`${T}/reasignacion`).request.body).toEqual({ operadorId: BETO.operadorId, motivo: 'Cambio de turno' })
  })

  it('en vivo · un aviso más nuevo trae solo lo que falta; uno viejo o de otro ticket no pide nada', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio())
    http.expectOne(`${A}/tiempo-real/boletos`).flush({ boleto: 'b', ruta: '/r', subprotocolo: 's' })
    await esperar(f)
    const socket = SocketDePrueba.ultimo!
    socket.marco({ tipo: 'novedad_soporte', ticketId: ID, secuencia: 1, version: 2 })
    socket.marco({ tipo: 'novedad_soporte', ticketId: 'otro', secuencia: 9, version: 9 })
    await esperar(f)
    http.expectNone((r) => r.method === 'GET' && r.url === `${T}/mensajes`)
    await escribir(f, 'Tu respuesta a la persona', 'borrador')
    socket.marco({ tipo: 'novedad_soporte', ticketId: ID, secuencia: 2, version: 3 })
    await esperar(f)
    const p = http.expectOne((r) => r.method === 'GET' && r.url === `${T}/mensajes`)
    expect(p.request.params.get('despuesDeSecuencia')).toBe('1')
    p.flush({ elementos: [mensaje(2, 'PERSONA', 'Sigo sin verlo')], hayAnteriores: true, hayPosteriores: false })
    await esperar(f)
    expect(f.nativeElement.querySelector('ap-hilo-del-ticket')!.textContent).toContain('Sigo sin verlo')
    expect([...document.querySelectorAll('textarea')].some((x) => x.value === 'borrador')).toBe(true)
  })

  it('inválido · 404 (inexistente o propio): error accionable, sin datos', async () => {
    const { http, f } = await abrir()
    http.expectOne((r) => r.method === 'GET' && r.url === T).flush({ codigo: 'AP-VAL-05', mensaje: 'x' }, { status: 404, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No pudimos abrir el ticket.')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('el historial se lee en palabras y el enlace a la persona exige su permiso', async () => {
    const { http, f } = await abrir(['TICKET_ATENDER', 'PARTICIPANTES_LEER'])
    contestarFicha(http, mio(), undefined, [], [
      evento(3, { tipo: 'PRIORIDAD', porLaPersona: false, actor: BETO, de: 'ALTA', a: 'URGENTE', motivo: 'monto alto' }),
      evento(2, { tipo: 'ESTADO', porLaPersona: false, de: 'RESUELTO', a: 'CERRADO' }),
      evento(1, {}),
    ])
    await esperar(f)
    const t = texto(f)
    expect(t).toContain('Cambió la prioridad de Alta a Urgente')
    expect(t).toContain('«monto alto»')
    expect(t).toContain('Pasó de «Resuelto» a «Cerrado»')
    expect(t).toContain('El sistema')
    expect(t).toContain('Abrir la ficha de la persona')
  })
})
