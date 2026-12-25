import type { ComponentFixture } from '@angular/core/testing'
import { SituacionDelAviso, type AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import { describe, expect, it } from 'vitest'
import { asentar, boton, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { aviso, conFallidos, INCIDENTE, LISTA, lista, OTRA, PERSONA } from './incidente.pruebas'
import { PantallaDeIncidente } from './pantalla-de-incidente'
import { textosDeIncidente as T } from './textos'

const BASE = `${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}`
const AFECTADOS = `${BASE}/afectados`

async function abrir(estado: AvisoALosAfectados) {
  const m = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
  m.http.expectOne(AFECTADOS).flush(estado)
  await asentar(m.fixture)
  return m
}

const casilla = (fixture: ComponentFixture<unknown>, texto: string) =>
  [...(fixture.nativeElement as HTMLElement).querySelectorAll('ap-casilla')].find((c) => c.textContent?.includes(texto))!.querySelector('input')!

async function pegar(fixture: ComponentFixture<unknown>, texto: string, dato: string | null = 'Contraseña') {
  if (dato && !casilla(fixture, dato).checked) casilla(fixture, dato).click()
  const area = (fixture.nativeElement as HTMLElement).querySelector('textarea')!
  area.value = texto
  area.dispatchEvent(new Event('input'))
  ;(fixture.nativeElement as HTMLElement).querySelector('form')!.dispatchEvent(new Event('submit'))
  await asentar(fixture)
}

/** CU-55 · la pantalla del aviso **[UI contra HTTP simulado: contrato real de cumplimiento 2.5.0]**. */
describe('PantallaDeIncidente · CU-55', () => {
  it('cargando: lo dice y no ofrece ninguna acción', () => {
    const { fixture } = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-esqueleto')).toBeTruthy()
    expect((fixture.nativeElement as HTMLElement).querySelector('button')).toBeNull()
  })

  it.each([
    [403, undefined, T.sinPermiso],
    [422, 'AP-CU55-03', T.noExiste],
    [503, undefined, T.errorTitulo],
  ])('error %i %s: dice qué pasó', async (estado, codigo, texto) => {
    const { fixture, http } = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
    rechazar(http.expectOne(AFECTADOS), estado, codigo)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(texto)
  })

  it('sin lista: carga los identificadores, manda solo eso y vuelve a leer', async () => {
    const { fixture, http } = await abrir(aviso())
    expect(textoDe(fixture)).toContain('Nadie recibió un aviso.')
    const desde = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input[type=date]')!
    desde.value = '2026-12-20'
    desde.dispatchEvent(new Event('input'))
    casilla(fixture, 'Contacto').click()
    await pegar(fixture, `${PERSONA}\n${OTRA}`)
    const pedido = http.expectOne(AFECTADOS)
    expect(pedido.request.body).toEqual({ usuarioIds: [PERSONA, OTRA], datos: ['CONTACTO', 'CONTRASENA'], desde: '2026-12-20' })
    expect(boton(fixture, T.carga.enviando)?.disabled).toBe(true)
    pedido.flush(lista(false))
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(aviso({ situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista(false) }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.carga.cargada)
    http.verify()
  })

  it('carga inválida: el error queda en el campo, lo escrito se conserva y no se pide nada', async () => {
    const { fixture, http } = await abrir(aviso())
    await pegar(fixture, 'Ana')
    const area = (fixture.nativeElement as HTMLElement).querySelector('textarea')!
    expect(area.getAttribute('aria-invalid')).toBe('true')
    expect(area.value).toBe('Ana')
    http.verify()
  })

  it('sin marcar qué datos se alcanzaron no se carga: es lo que va a leer la persona', async () => {
    const { fixture, http } = await abrir(aviso())
    await pegar(fixture, PERSONA, null)
    expect(textoDe(fixture)).toContain(T.carga.sinDatos)
    http.verify()
  })

  it('el rechazo de la lista va al campo; quedarse sin respuesta pide actualizar antes de repetir', async () => {
    const { fixture, http } = await abrir(aviso())
    await pegar(fixture, PERSONA)
    rechazar(http.expectOne(AFECTADOS), 422, 'AP-CU55-05')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No se cargó a nadie')
    expect((fixture.nativeElement as HTMLElement).querySelector('textarea')!.value).toBe(PERSONA)
    await pegar(fixture, OTRA)
    http.expectOne(AFECTADOS).error(new ProgressEvent('error'))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.sinConfirmar)
  })

  it('quien la cargó no ve el botón de confirmar, y puede descartarla', async () => {
    const { fixture, http } = await abrir(aviso({ situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista(false) }))
    const visibles = [...(fixture.nativeElement as HTMLElement).querySelectorAll('.tarjeta button')].map((b) => b.textContent?.trim())
    expect(visibles).toContain(T.lista.descartar)
    expect(visibles).not.toContain(T.lista.confirmar)
    expect(textoDe(fixture)).toContain(T.lista.propia)
    boton(fixture, T.lista.descartar)!.click()
    await asentar(fixture)
    botonConfirmar(fixture).click()
    const pedido = http.expectOne(`${AFECTADOS}/${LISTA}/resolucion`)
    expect(pedido.request.body).toEqual({ decision: 'DESCARTAR' })
    pedido.flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(aviso())
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.lista.descartada)
  })

  it('otra persona confirma: pregunta antes, manda una sola vez y muestra lo que quedó', async () => {
    const { fixture, http } = await abrir(aviso({ situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista() }))
    expect(textoDe(fixture)).toContain('El aviso va a decir que se alcanzaron: contacto (teléfono, correo, dirección), contraseña; desde el 20 dic 2026.')
    boton(fixture, T.lista.confirmar)!.click()
    await asentar(fixture)
    http.expectNone(`${AFECTADOS}/${LISTA}/resolucion`)
    expect(textoDe(fixture)).toContain('¿Avisar a estas 2 personas?')
    botonConfirmar(fixture).click()
    botonConfirmar(fixture).click()
    http.expectOne(`${AFECTADOS}/${LISTA}/resolucion`).flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(aviso({ situacion: SituacionDelAviso.Avisando, afectados: 2, enCamino: 2 }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Avisando')
    http.verify()
  })

  it('si otra persona la resolvió antes, lo dice y vuelve a leer', async () => {
    const { fixture, http } = await abrir(aviso({ situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista() }))
    boton(fixture, T.lista.confirmar)!.click()
    await asentar(fixture)
    botonConfirmar(fixture).click()
    rechazar(http.expectOne(`${AFECTADOS}/${LISTA}/resolucion`), 422, 'AP-CU55-06')
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(aviso({ situacion: SituacionDelAviso.Avisado, afectados: 2, avisados: 2, notificadoEn: '2026-12-25T15:00:00Z' }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Esa lista ya la resolvió otra persona.')
    expect(textoDe(fixture)).toContain('Marcado como notificado el 25 dic 2026')
  })

  it('con fallidos: el conteo a la vista, los identificadores solo si se piden, y se puede cerrar', async () => {
    const { fixture, http } = await abrir(conFallidos())
    expect(textoDe(fixture)).toContain('A alguien no le llegó')
    expect(textoDe(fixture)).toContain(T.personas.rastro)
    http.verify() // mirar personas deja rastro: no se piden solas
    const personas = (r: { url: string }) => r.url === `${AFECTADOS}/personas`
    boton(fixture, T.personas.ver)!.click()
    const primera = http.expectOne(personas)
    expect(primera.request.params.get('situacion')).toBe('SIN_ENTREGAR')
    primera.flush({ items: [{ usuarioId: PERSONA }], proximoDespuesDe: PERSONA })
    await asentar(fixture)
    boton(fixture, T.personas.mas)!.click()
    const segunda = http.expectOne(personas)
    expect(segunda.request.params.get('despuesDe')).toBe(PERSONA)
    segunda.flush({ items: [{ usuarioId: OTRA }] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(PERSONA)
    expect(textoDe(fixture)).toContain(OTRA)
    expect(boton(fixture, T.personas.mas)).toBeUndefined()

    boton(fixture, T.cerrar.accion)!.click()
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('¿Cerrar la notificación con 2 personas sin avisar?')
    botonConfirmar(fixture).click()
    http.expectOne(`${BASE}/notificaciones`).flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush({ ...conFallidos(), sePuedeCerrar: false, notificadoEn: '2026-12-26T15:00:00Z' })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('A alguien no le llegó')
    expect(boton(fixture, T.cerrar.accion)).toBeUndefined()
  })

  it('si fallan los identificadores, se puede reintentar', async () => {
    const { fixture, http } = await abrir(conFallidos())
    boton(fixture, T.personas.ver)!.click()
    rechazar(http.expectOne((r) => r.url === `${AFECTADOS}/personas`), 503)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.personas.error)
  })

  it('marcado antes sin destinatarios: dice que no hay constancia y deja cargar la lista', async () => {
    const { fixture } = await abrir(aviso({ situacion: SituacionDelAviso.SinConstancia, notificadoEn: '2026-11-01T15:00:00Z' }))
    expect(textoDe(fixture)).toContain('Sin constancia de aviso')
    expect(textoDe(fixture)).toContain('no hay prueba de que alguien se haya enterado')
    expect((fixture.nativeElement as HTMLElement).querySelector('textarea')).toBeTruthy()
  })

  it('sin datos personales no ofrece cargar a nadie', async () => {
    const { fixture } = await abrir(aviso({ situacion: SituacionDelAviso.NoCorresponde }))
    expect((fixture.nativeElement as HTMLElement).querySelector('textarea')).toBeNull()
  })
})
