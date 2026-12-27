import { describe, expect, it } from 'vitest'
import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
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

const EVIDENCIA = 'e'.repeat(40)

/** Escribe el código y confirma: abre el desafío atado al expediente y lo verifica (identidad simulada). */
async function firmar(f: ComponentFixture<unknown>, http: HttpTestingController) {
  const codigo = el(f).querySelector('ap-campo-otp input') as HTMLInputElement
  codigo.value = '123456'
  codigo.dispatchEvent(new Event('input'))
  f.detectChanges()
  botonConfirmar(f).click()
  const desafio = http.expectOne(`${GW}/sesiones/desafios`)
  expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-garantia', acto: 'CONFIRMAR_ANULACION_DE_EXPEDIENTE', recurso: ID, monto: '500.00', moneda: 'BOB' })
  desafio.flush({ desafioId: 'd1', expiraEn: new Date(Date.now() + 300_000).toISOString(), tipoDeFactor: 'TOTP' })
  http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: EVIDENCIA })
  await asentar(f)
}

/** R-GAR-32 **[UI contra HTTP simulado: contratos de garantía 6.0.0 e identidad 2.43.0]**. */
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

  it('al proponer y al confirmar dice que anular no perdona la cuota', async () => {
    const aviso = 'Anular no perdona la cuota: si está pendiente, sigue pendiente, y no se podrá abrir otro caso por ella.'
    const proponer = await abrir(estado())
    expect(textoDe(proponer.fixture)).toContain(aviso)
    TestBed.resetTestingModule()
    const confirmar = await abrir(estado({ propuesta: propuesta(false) }))
    botonDe(el(confirmar.fixture), T.panel.confirmar)!.click()
    confirmar.fixture.detectChanges()
    expect(el(confirmar.fixture).querySelector('dialog[open]')?.textContent).toContain(aviso)
  })

  it('propuesta mía: no se ofrece confirmar, solo retirarla', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(true) }))
    expect(botonDe(el(fixture), T.panel.confirmar)).toBeUndefined()
    expect(textoDe(fixture)).toContain(T.panel.esMia)
    botonDe(el(fixture), T.panel.retirar)!.click()
    expect(http.expectOne(`${ANULACION}/rechazo`).request.body).toEqual({ propuestaId: PROPUESTA })
  })

  it('propuesta de otra persona: confirmar pide el segundo factor atado al expediente y manda la propuesta que se vio', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(false) }))
    botonDe(el(fixture), T.panel.confirmar)!.click()
    fixture.detectChanges()
    http.expectNone(`${ANULACION}/confirmacion`)
    botonConfirmar(fixture).click()
    fixture.detectChanges()
    expect(textoDe(fixture), 'sin código no se manda nada').toContain(T.errores.faltaCodigo)
    http.expectNone(`${GW}/sesiones/desafios`)
    await firmar(fixture, http)
    const req = http.expectOne(`${ANULACION}/confirmacion`)
    expect(req.request.body).toEqual({ propuestaId: PROPUESTA, evidenciaMfa: EVIDENCIA })
    req.flush(estado({ anulado: true }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.panel.confirmado)
  })

  it('segundo factor rechazado (AP-CU25-28): queda abierto, lo dice en el campo y no reusa la evidencia', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(false) }))
    botonDe(el(fixture), T.panel.confirmar)!.click()
    fixture.detectChanges()
    await firmar(fixture, http)
    rechazar(http.expectOne(`${ANULACION}/confirmacion`), 422, 'AP-CU25-28')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.segundoFactor)
    expect((el(fixture).querySelector('dialog') as HTMLDialogElement).open).toBe(true)
    await firmar(fixture, http)
    http.expectOne(`${ANULACION}/confirmacion`)
  })

  it('confirmar sin respuesta: reintenta con la misma evidencia, sin pedir otro código', async () => {
    const { fixture, http } = await abrir(estado({ propuesta: propuesta(false) }))
    botonDe(el(fixture), T.panel.confirmar)!.click()
    fixture.detectChanges()
    await firmar(fixture, http)
    http.expectOne(`${ANULACION}/confirmacion`).error(new ProgressEvent('error'))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.sinConfirmar)
    botonConfirmar(fixture).click()
    http.expectNone(`${GW}/sesiones/desafios`)
    expect(http.expectOne(`${ANULACION}/confirmacion`).request.body).toEqual({ propuestaId: PROPUESTA, evidenciaMfa: EVIDENCIA })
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
