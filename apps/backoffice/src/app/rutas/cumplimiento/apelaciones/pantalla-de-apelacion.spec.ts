import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { botonDe, expediente, ID, llenar } from '../descargos/descargo.pruebas'
import { ALEGATO, apelacion, apelado } from './apelacion.pruebas'
import { PantallaDeApelacion } from './pantalla-de-apelacion'
import { textosApelaciones as T } from './textos'

const LECTURA = `${GW}/incumplimientos/${ID}`
const RESOLUCION = `${LECTURA}/descargo/apelacion/resolucion`
const MOTIVO = 'El extracto confirma la fecha del pago'
const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement

async function abrir(cuerpo: Record<string, unknown> = apelado(), permisos = ['INCUMPLIMIENTO_RESOLVER']) {
  const m = montar(PantallaDeApelacion, permisos, 'OPERADOR', { expedienteId: ID })
  m.http.expectOne(LECTURA).flush(cuerpo)
  await asentar(m.fixture)
  return m
}

async function decidir(f: ComponentFixture<unknown>, decision: 'ACEPTAR' | 'RECHAZAR', resolucion = MOTIVO) {
  llenar(f, { decision, resolucion })
  botonDe(el(f), T.resolver.confirmar)!.click()
  f.detectChanges()
  botonDe(el(f).querySelector('dialog[open]')!, T.resolver.confirmar)!.click()
  f.detectChanges()
}

/** CU-25 · una apelación y su decisión **[UI contra HTTP simulado: contrato real de garantía 5.3.0]**. */
describe('PantallaDeApelacion · consultarExpediente + resolverApelacion', () => {
  it('con datos: el caso, el descargo, por qué se rechazó y lo que alega, antes de la decisión', async () => {
    const { fixture } = await abrir()
    const t = textoDe(fixture)
    for (const dato of ['EXP-PRUEBA-0001', 'Ya pagué, adjunto el comprobante', 'El comprobante no coincide', ALEGATO, 'quedan']) expect(t).toContain(dato)
    expect(t.indexOf(ALEGATO)).toBeLessThan(t.indexOf(T.resolver.titulo))
    expect(await axe(el(fixture))).toHaveNoViolations()
  })

  it.each([
    ['ACEPTAR', true, 'ACEPTADA'],
    ['RECHAZAR', false, 'RECHAZADA'],
  ] as const)('correcto: %s pide confirmación, envía una sola vez y muestra lo que quedó', async (decision, aceptada, estado) => {
    const { fixture, http } = await abrir()
    await decidir(fixture, decision, `  ${MOTIVO}  `)
    const pedido = http.expectOne(RESOLUCION)
    expect(pedido.request.body).toEqual({ aceptada, resolucion: MOTIVO })
    expect(botonDe(el(fixture), T.resolver.enviando)?.disabled).toBe(true)
    pedido.flush({ apelacionId: 'a', estado, estadoDelExpediente: 'SUBSANADO' })
    await asentar(fixture)
    http.expectOne(LECTURA).flush(apelado({ estado, resolucion: MOTIVO, resueltaEn: '2026-12-10T10:00:00Z' }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.resolver.hecho[estado])
    expect(textoDe(fixture)).toContain(T.detalle.yaResuelta)
    expect(textoDe(fixture)).toContain(MOTIVO)
    expect(el(fixture).querySelector('textarea')).toBeNull()
    expect(document.activeElement?.textContent).toContain(T.resolver.hecho[estado])
    http.verify()
  })

  it.each(['', '   '])('inválido: sin decisión ni motivo («%s») cada error queda en su campo y no se envía nada', async (motivo) => {
    const { fixture, http } = await abrir()
    llenar(fixture, { resolucion: motivo })
    botonDe(el(fixture), T.resolver.confirmar)!.click()
    fixture.detectChanges()
    expect(textoDe(fixture)).toContain(T.errores.decision)
    expect(textoDe(fixture)).toContain(T.errores.resolucion)
    expect(el(fixture).querySelector('textarea')?.getAttribute('aria-invalid')).toBe('true')
    expect(await axe(el(fixture))).toHaveNoViolations()
    http.verify()
  })

  it.each(['RESOLVIO_EL_DESCARGO', 'ES_EL_IMPUTADO'])('cuatro ojos: con %s se lee el caso, se dice por qué y no se ofrece decidir', async (impedimento) => {
    const { fixture } = await abrir(apelado({ impedimento }))
    expect(textoDe(fixture)).toContain(ALEGATO)
    expect(textoDe(fixture)).toContain(T.detalle.impedimentos[impedimento])
    expect(el(fixture).querySelector('form')).toBeNull()
  })

  it.each([
    [422, 'AP-CU25-09', T.errores.mismaPersona],
    [422, 'AP-CU25-05', T.errores.imputado],
    [422, 'AP-CU25-10', T.errores.yaResuelta],
    [404, 'AP-CU25-02', T.errores.noDisponible],
    [403, 'AP-SEG-01', T.errores.sinPermiso],
    [400, undefined, T.errores.resolucionServidor],
    [500, undefined, T.errores.generico],
  ])('inválido: un %i %s se explica sin el texto del servidor y conserva el motivo', async (estado, codigo, mensaje) => {
    const { fixture, http } = await abrir()
    await decidir(fixture, 'ACEPTAR')
    rechazar(http.expectOne(RESOLUCION), estado, codigo)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(mensaje)
    expect(textoDe(fixture)).not.toContain('texto del servidor')
    expect(textoDe(fixture)).not.toContain(T.resolver.hecho.ACEPTADA)
    expect((el(fixture).querySelector('textarea') as HTMLTextAreaElement).value).toBe(MOTIVO)
  })

  it('sin respuesta: no afirma que se guardó y ofrece reintentar', async () => {
    const { fixture, http } = await abrir()
    await decidir(fixture, 'RECHAZAR')
    http.expectOne(RESOLUCION).error(new ProgressEvent('error'))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.sinConfirmar)
    expect(botonDe(el(fixture), T.resolver.reintentar)).toBeTruthy()
  })

  it('vacío: un expediente sin apelación orienta y no ofrece decidir', async () => {
    const { fixture } = await abrir(expediente({ apelacion: null }))
    expect(textoDe(fixture)).toContain(T.detalle.sinApelacion)
    expect(el(fixture).querySelector('form')).toBeNull()
  })

  it.each(['ACEPTADA', 'RECHAZADA', 'DESISTIDA'])('límite: una apelación %s es historial', async (estado) => {
    const { fixture } = await abrir({ ...apelado(), apelacion: apelacion({ estado, impedimento: 'RESOLVIO_EL_DESCARGO' }) })
    expect(textoDe(fixture)).toContain(T.detalle.yaResuelta)
    expect(el(fixture).querySelector('form')).toBeNull()
  })
})
