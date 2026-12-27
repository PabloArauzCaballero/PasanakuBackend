import { describe, expect, it } from 'vitest'
import type { ComponentFixture } from '@angular/core/testing'
import { asentar, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { BandejaDeAnulaciones } from './bandeja-de-anulaciones'
import { botonDe, expediente, ID } from './descargo.pruebas'
import { PantallaDeAnulacion } from './pantalla-de-anulacion'
import { textosAnulacion as T } from './textos-anulacion'

const LECTURA = `${GW}/incumplimientos/${ID}`
const ANULACION = `${LECTURA}/anulacion`
const PROPUESTA = 'b3000000-0000-4000-8000-000000000021'
const estado = (sobre: Record<string, unknown> = {}) => ({ expedienteId: ID, anulado: false, impedimento: null, propuesta: null, ...sobre })
const propuesta = (esMia: boolean) => ({ propuestaId: PROPUESTA, motivo: 'Cuota equivocada', propuestaEn: '2026-12-27T10:00:00Z', esMia })

const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement

async function abrir(cuerpo: Record<string, unknown>) {
  const m = montar(PantallaDeAnulacion, ['INCUMPLIMIENTO_RESOLVER'], 'OPERADOR', { expedienteId: ID })
  m.http.expectOne(LECTURA).flush(expediente())
  await asentar(m.fixture)
  m.http.expectOne(ANULACION).flush(cuerpo)
  await asentar(m.fixture)
  return m
}

function escribir(f: ComponentFixture<unknown>, texto: string) {
  const area = el(f).querySelector('textarea') as HTMLTextAreaElement
  area.value = texto
  area.dispatchEvent(new Event('input'))
  f.detectChanges()
}

/** R-GAR-32 **[UI contra HTTP simulado: contrato de garantía 5.9.0]**. */
describe('PantallaDeAnulacion · dos personas', () => {
  it('sin propuesta: exige el motivo y lo manda recortado, sin confirmar nada', async () => {
    const { fixture, http } = await abrir(estado())
    expect(botonDe(el(fixture), T.panel.confirmar)).toBeUndefined()
    botonDe(el(fixture), T.panel.proponer)!.click()
    fixture.detectChanges()
    expect(textoDe(fixture)).toContain(T.errores.motivo)
    http.expectNone(`${ANULACION}/propuesta`)
    escribir(fixture, '  Cuota equivocada  ')
    botonDe(el(fixture), T.panel.proponer)!.click()
    const req = http.expectOne(`${ANULACION}/propuesta`)
    expect(req.request.body).toEqual({ motivo: 'Cuota equivocada' })
    req.flush(estado({ propuesta: propuesta(true) }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.panel.propuesto)
  })

  it('propuesta mía: no se ofrece confirmar, solo retirarla', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(true) }))
    expect(botonDe(el(fixture), T.panel.confirmar)).toBeUndefined()
    expect(textoDe(fixture)).toContain(T.panel.esMia)
    botonDe(el(fixture), T.panel.retirar)!.click()
    expect(http.expectOne(`${ANULACION}/rechazo`).request.body).toEqual({ propuestaId: PROPUESTA })
  })

  it('propuesta de otra persona: confirmar pide confirmación y manda la propuesta que se vio', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(false) }))
    botonDe(el(fixture), T.panel.confirmar)!.click()
    fixture.detectChanges()
    http.expectNone(`${ANULACION}/confirmacion`)
    botonConfirmar(fixture).click()
    const req = http.expectOne(`${ANULACION}/confirmacion`)
    expect(req.request.body).toEqual({ propuestaId: PROPUESTA })
    req.flush(estado({ anulado: true }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.panel.confirmado)
  })

  it('si ya se decidió (AP-CU25-26) lo dice y vuelve a leer', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(false) }))
    botonDe(el(fixture), T.panel.rechazar)!.click()
    rechazar(http.expectOne(`${ANULACION}/rechazo`), 409, 'AP-CU25-26')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.yaDecidida)
    http.expectOne(ANULACION).flush(estado())
  })

  it('sin respuesta: no afirma que se guardó y conserva el motivo', async () => {
    const { fixture, http } = await abrir(estado())
    escribir(fixture, 'Cuota equivocada')
    botonDe(el(fixture), T.panel.proponer)!.click()
    http.expectOne(`${ANULACION}/propuesta`).error(new ProgressEvent('error'))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.sinConfirmar)
    expect((el(fixture).querySelector('textarea') as HTMLTextAreaElement).value).toBe('Cuota equivocada')
  })

  it.each(Object.entries(T.panel.impedimentos))('impedimento %s: lo explica y no ofrece proponer', async (impedimento, texto) => {
    const { fixture } = await abrir(estado({ impedimento }))
    expect(textoDe(fixture)).toContain(texto)
    expect(el(fixture).querySelector('textarea')).toBeNull()
  })

  it('cargando y error de la anulación: reintentar vuelve a leer', async () => {
    const { fixture, http } = montar(PantallaDeAnulacion, ['INCUMPLIMIENTO_RESOLVER'], 'OPERADOR', { expedienteId: ID })
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    expect(el(fixture).querySelector('ap-panel-de-anulacion ap-esqueleto')).toBeTruthy()
    rechazar(http.expectOne(ANULACION), 500)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.panel.errorTitulo)
    botonDe(el(fixture), 'Volver a intentar')!.click()
    http.expectOne(ANULACION).flush(estado())
  })

  it('la cola dice quién puede confirmar cada una, y vacía orienta', async () => {
    const { fixture, http } = montar(BandejaDeAnulaciones, ['INCUMPLIMIENTO_RESOLVER'])
    const fila = { expedienteId: ID, codigoExpediente: 'EXP-PRUEBA-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, motivo: 'Cuota equivocada', propuestaEn: '2026-12-27T10:00:00Z', esMia: true }
    http.expectOne((r) => r.url === `${GW}/incumplimientos/anulaciones`).flush({ items: [fila], pagina: 1, limite: 25, total: 1 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('EXP-PRUEBA-0001')
    expect(textoDe(fixture)).toContain(T.lista.mia)
  })

  it('la cola vacía lo dice', async () => {
    const { fixture, http } = montar(BandejaDeAnulaciones, ['INCUMPLIMIENTO_RESOLVER'])
    http.expectOne((r) => r.url === `${GW}/incumplimientos/anulaciones`).flush({ items: [], pagina: 1, limite: 25, total: 0 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.lista.vacio)
  })
})
