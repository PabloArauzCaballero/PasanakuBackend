import { describe, expect, it } from 'vitest'
import { asentar, boton, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { conFallidos, INCIDENTE, PERSONA } from './incidente.pruebas'
import { PantallaDeIncidente } from './pantalla-de-incidente'
import { textosDeIncidente as T } from './textos'

const AFECTADOS = `${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}/afectados`

async function abrirElRegistro() {
  const m = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
  m.http.expectOne(AFECTADOS).flush(conFallidos())
  await asentar(m.fixture)
  boton(m.fixture, T.personas.ver)!.click()
  m.http.expectOne((r) => r.url === `${AFECTADOS}/personas`).flush({ items: [{ usuarioId: PERSONA }] })
  await asentar(m.fixture)
  boton(m.fixture, T.otroMedio.registrar)!.click()
  await asentar(m.fixture)
  return m
}

/** CU-55 · avisar por otro medio, desde la pantalla del incidente **[UI contra HTTP simulado]**. */
describe('RegistroPorOtroMedio · CU-55', () => {
  it('por otro medio: pide cómo y cuándo, lo registra una vez con la hora de La Paz y se cuenta aparte', async () => {
    const { fixture, http } = await abrirElRegistro()
    boton(fixture, T.otroMedio.guardar)!.click()
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.otroMedio.sinMedio)
    expect(textoDe(fixture)).toContain(T.otroMedio.sinFecha)
    const el = fixture.nativeElement as HTMLElement
    el.querySelector<HTMLInputElement>('input[value=LLAMADA]')!.click()
    const cuando = el.querySelector<HTMLInputElement>('input[type=datetime-local]')!
    cuando.value = '2026-12-26T09:30'
    cuando.dispatchEvent(new Event('input'))
    await asentar(fixture)
    boton(fixture, T.otroMedio.guardar)!.click()
    await asentar(fixture)
    const pedido = http.expectOne(`${AFECTADOS}/personas/${PERSONA}/aviso-por-otro-medio`)
    expect(pedido.request.body.medio).toBe('LLAMADA')
    expect(new Date(pedido.request.body.cuando).toISOString()).toBe('2026-12-26T13:30:00.000Z')
    expect(boton(fixture, T.otroMedio.guardando)?.disabled).toBe(true)
    pedido.flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush({ ...conFallidos(), sinEntregar: 1, avisadosPorOtroMedio: 1 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.otroMedio.hecho)
    expect(textoDe(fixture)).toContain(T.avisadas)
  })

  it('por otro medio: el rechazo se explica y lo escrito se conserva', async () => {
    const { fixture, http } = await abrirElRegistro()
    const el = fixture.nativeElement as HTMLElement
    el.querySelector<HTMLInputElement>('input[value=CARTA]')!.click()
    const cuando = el.querySelector<HTMLInputElement>('input[type=datetime-local]')!
    cuando.value = '2020-01-01T09:30'
    cuando.dispatchEvent(new Event('input'))
    boton(fixture, T.otroMedio.guardar)!.click()
    rechazar(http.expectOne(`${AFECTADOS}/personas/${PERSONA}/aviso-por-otro-medio`), 422, 'AP-CU55-09')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No se registró')
    expect(el.querySelector<HTMLInputElement>('input[type=datetime-local]')!.value).toBe('2020-01-01T09:30')
  })
})
