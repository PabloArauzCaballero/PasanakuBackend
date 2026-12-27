import { describe, expect, it } from 'vitest'
import type { ComponentFixture } from '@angular/core/testing'
import { asentar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { botonDe, expediente, ID, llenar } from './descargo.pruebas'
import { PantallaDeDescargo } from './pantalla-de-descargo'
import { textosDescargos as T } from './textos'

const LECTURA = `${GW}/incumplimientos/${ID}`
const RESOLUCION = `${LECTURA}/descargo/resolucion`
const SALIDA = { descargoId: 'd', estadoDelDescargo: 'RECHAZADO', estadoDelExpediente: 'EN_GESTION_COBRANZA' }
const FUNDAMENTO = 'El comprobante no coincide con el aporte'

const abrir = (permisos = ['INCUMPLIMIENTO_RESOLVER']) => montar(PantallaDeDescargo, permisos, 'OPERADOR', { expedienteId: ID })
const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement

async function confirmar(f: ComponentFixture<unknown>) {
  botonDe(el(f), T.resolver.confirmar)!.click()
  f.detectChanges()
  const dialogo = el(f).querySelector('dialog[open]') as HTMLElement
  expect(dialogo).toBeTruthy()
  botonDe(dialogo, T.resolver.confirmar)!.click()
  f.detectChanges()
}

/** P-12 · el expediente y su resolución **[UI contra HTTP simulado: contrato real de garantía 1.6.0]**. */
describe('PantallaDeDescargo · P-12 consultarExpediente + resolverDescargo', () => {
  it('cargando: mientras no responde hay un estado de carga y ninguna decisión posible', async () => {
    const { fixture } = abrir()
    expect(el(fixture).querySelector('ap-esqueleto')).toBeTruthy()
    expect(el(fixture).querySelector('textarea')).toBeNull()
  })

  it.each([
    ['con reemplazo enlaza al expediente anulado', 'b3000000-0000-4000-8000-000000000010'],
    ['sin reemplazo no hay enlace', null],
  ])('reemplazo: %s', async (_caso, anterior) => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente({ reemplazaA: anterior }))
    await asentar(fixture)
    const enlace = Array.from(el(fixture).querySelectorAll('a')).find((a) => a.textContent?.trim() === T.detalle.reemplazaA)
    expect(enlace?.getAttribute('href') ?? null).toBe(anterior && `/cumplimiento/descargos/${anterior}`)
  })

  it('con datos: muestra el estado corriente, el argumento y la evidencia por referencia, y ofrece resolver', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    const t = textoDe(fixture)
    expect(t).toContain('EXP-PRUEBA-0001')
    expect(t).toContain('Notificado')
    expect(t).toContain('Ya pagué, adjunto el comprobante')
    expect(t).toContain('comprobante-0001')
    expect(t).toContain('Registro del sistema: Recordatorios acusados')
    expect(t).toContain('500.00 BOB')
    expect(el(fixture).querySelector('textarea')).toBeTruthy()
  })

  it('correcto: rechazar con fundamento pide confirmación, manda el cuerpo exacto, bloquea el doble envío y vuelve a leer el expediente', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    llenar(fixture, { decision: 'RECHAZAR', resolucion: `  ${FUNDAMENTO}  ` })
    await confirmar(fixture)
    const req = http.expectOne(RESOLUCION)
    expect(req.request.method).toBe('POST')
    expect(req.request.body).toEqual({ aceptado: false, resolucion: FUNDAMENTO })
    expect(botonDe(el(fixture), T.resolver.enviando)?.disabled).toBe(true)
    req.flush(SALIDA)
    await asentar(fixture)
    http.expectOne(LECTURA).flush(expediente({ estado: 'EN_GESTION_COBRANZA', descargo: { ...expediente().descargo, estado: 'RECHAZADO', resolucion: FUNDAMENTO, resueltoEn: '2026-12-07T10:00:00Z' } }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.resolver.hecho.RECHAZADO)
    expect(textoDe(fixture)).toContain(T.detalle.yaResuelto)
    expect(el(fixture).querySelector('textarea')).toBeNull()
    http.verify()
  })

  it('límite: un fundamento de 400 caracteres se envía entero', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    llenar(fixture, { decision: 'ACEPTAR', resolucion: 'x'.repeat(400) })
    await confirmar(fixture)
    const req = http.expectOne(RESOLUCION)
    expect(req.request.body).toEqual({ aceptado: true, resolucion: 'x'.repeat(400) })
    req.flush({ ...SALIDA, estadoDelDescargo: 'ACEPTADO', estadoDelExpediente: 'SUBSANADO' })
  })

  it('inválido: sin decisión ni fundamento cada error queda en su campo y no sale ninguna petición', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    botonDe(el(fixture), T.resolver.confirmar)!.click()
    fixture.detectChanges()
    expect(textoDe(fixture)).toContain(T.errores.decision)
    expect(textoDe(fixture)).toContain(T.errores.resolucion)
    expect(el(fixture).querySelector('textarea')?.getAttribute('aria-invalid')).toBe('true')
    expect(el(fixture).querySelector('dialog[open]')).toBeNull()
    http.verify()
  })

  it('inválido: el imputado no resuelve su propio descargo (AP-CU25-05) y lo escrito se conserva', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    llenar(fixture, { decision: 'ACEPTAR', resolucion: FUNDAMENTO })
    await confirmar(fixture)
    rechazar(http.expectOne(RESOLUCION), 422, 'AP-CU25-05')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.imputado)
    expect((el(fixture).querySelector('textarea') as HTMLTextAreaElement).value).toBe(FUNDAMENTO)
    expect(botonDe(el(fixture), T.resolver.confirmar)?.disabled).toBe(false)
  })

  it('inválido: un 400 del servidor va al campo del fundamento, no a un aviso genérico', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    llenar(fixture, { decision: 'ACEPTAR', resolucion: FUNDAMENTO })
    await confirmar(fixture)
    rechazar(http.expectOne(RESOLUCION), 400)
    await asentar(fixture)
    expect(el(fixture).querySelector('textarea')?.getAttribute('aria-invalid')).toBe('true')
    expect(textoDe(fixture)).toContain(T.errores.resolucionServidor)
  })

  it('sin respuesta: no afirma que se guardó, conserva lo escrito y ofrece reintentar', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    llenar(fixture, { decision: 'RECHAZAR', resolucion: FUNDAMENTO })
    await confirmar(fixture)
    http.expectOne(RESOLUCION).error(new ProgressEvent('error'))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.sinConfirmar)
    expect(textoDe(fixture)).not.toContain(T.resolver.hecho.RECHAZADO)
    expect((el(fixture).querySelector('textarea') as HTMLTextAreaElement).value).toBe(FUNDAMENTO)
    expect(botonDe(el(fixture), T.resolver.reintentar)).toBeTruthy()
  })

  it('vacío: un expediente sin descargo orienta a volver y no ofrece resolver', async () => {
    const { fixture, http } = abrir()
    http.expectOne(LECTURA).flush(expediente({ descargo: null }))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.detalle.sinDescargo)
    expect(el(fixture).querySelector('textarea')).toBeNull()
  })

  it('error: un 404 dice que el expediente no existe o no se puede ver, sin ofrecer resolver', async () => {
    const { fixture, http } = abrir()
    rechazar(http.expectOne(LECTURA), 404)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.detalle.noExiste)
    expect(el(fixture).querySelector('textarea')).toBeNull()
  })

  it('error: un 403 dice que falta el permiso', async () => {
    const { fixture, http } = abrir([])
    rechazar(http.expectOne(LECTURA), 403)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.detalle.sinPermiso)
  })

  it('error: un 500 muestra un error accionable sin el texto crudo del servidor y reintentar vuelve a leer', async () => {
    const { fixture, http } = abrir()
    rechazar(http.expectOne(LECTURA), 500)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.detalle.errorTitulo)
    expect(textoDe(fixture)).not.toContain('texto del servidor')
    botonDe(el(fixture), 'Volver a intentar')!.click()
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('EXP-PRUEBA-0001')
  })

  it('sin permiso en la sesión: el formulario se ve pero no se puede enviar y lo dice', async () => {
    const { fixture, http } = abrir([])
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.sinPermiso)
    expect(botonDe(el(fixture), T.resolver.confirmar)?.disabled).toBe(true)
  })
})
