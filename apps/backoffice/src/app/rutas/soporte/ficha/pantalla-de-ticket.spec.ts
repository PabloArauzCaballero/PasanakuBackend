import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, esperar, texto } from '../../publicidad/publicidad.apoyo'
import { BETO, contestarFicha, evento, mensaje, mio, nota, T, ticket } from '../soporte.apoyo'
import { textosDeSoporte } from '../textos'
import { abrir, contestarRefresco, escribir } from './ficha.apoyo'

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

  it('la operación adjunta dice si se comprobó que es de la persona', async () => {
    for (const suya of [true, false]) {
      const { http, f } = await abrir()
      contestarFicha(http, mio({ referencia: { tipo: 'MOVIMIENTO', id: '00000000-0000-4000-8000-0000000000c1' }, referenciaVerificada: suya }))
      await esperar(f)
      expect(texto(f).includes('Comprobamos que es de esta persona.')).toBe(suya)
      expect(texto(f).includes('Sin verificar')).toBe(!suya)
      f.destroy()
      TestBed.resetTestingModule()
    }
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

  it('cuenta suspendida: avisa que no se hable del motivo y ofrece un texto que no se manda solo ni borra lo escrito', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, mio({ cuentaSuspendida: true }))
    await esperar(f)
    expect(texto(f)).toContain('Esta persona tiene la cuenta suspendida.')
    expect(await axe(f.nativeElement)).toHaveNoViolations()

    const area = await escribir(f, 'Tu respuesta a la persona', 'Hola, te leo.')
    boton(f.nativeElement, 'Usar este texto')!.click()
    await esperar(f)
    expect(area.value).toBe(`Hola, te leo.\n\n${textosDeSoporte.suspendida.paraLaPersona}`)
    boton(f.nativeElement, 'Usar este texto')!.click()
    await esperar(f)
    expect(area.value.split('no puedo darte detalles')).toHaveLength(2)
    http.expectNone((r) => r.method === 'POST' && r.url === `${T}/mensajes`)
  })

  it('cuenta suspendida, límite: sin el ticket a su nombre ve el aviso pero no el botón; sin suspensión no hay aviso', async () => {
    const { http, f } = await abrir()
    contestarFicha(http, ticket({ cuentaSuspendida: true }))
    await esperar(f)
    expect(texto(f)).toContain('Esta persona tiene la cuenta suspendida.')
    expect(boton(f.nativeElement, 'Usar este texto')).toBeUndefined()
    boton(f.nativeElement, 'Tomar ticket')!.click()
    await esperar(f)
    http.expectOne(`${T}/toma`).flush(mio())
    await contestarRefresco(http, f, mio())
    expect(texto(f)).not.toContain('cuenta suspendida')
  })

  it('el texto para la persona no nombra ningún motivo ni a otra área', () => {
    expect(textosDeSoporte.suspendida.paraLaPersona).not.toMatch(/cumplimiento|seguridad|fraude|investiga|autoridad|motivo|lavado|descargo/i)
  })
})
