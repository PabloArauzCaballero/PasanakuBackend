import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import type { Sesion } from '../../../nucleo/sesion'
import { asentar, CODIGO, ENTREGA, EVIDENCIA, firmarEntrega, GW, prepararMesa, rechazo, texto, U, vista } from './mesa.apoyo'
import { PasoAutorizacion } from './paso-autorizacion'

/**
 * CU-22 autorización [UI contra HTTP simulado]: correcto, límite e inválido del contrato. B-59: firma con step-up v2
 * atado a la entrega y a su neto, **contra doble** de entregas 2.10.0 e identidad 1.2.0 (regla 65).
 */
describe('Mesa de entrega · [UI contra HTTP simulado] · paso 2 · autorizar', () => {
  let http: HttpTestingController
  let sesion: Sesion
  beforeEach(() => {
    ;({ http, sesion } = prepararMesa())
  })
  function montar(entrega: string | null = ENTREGA) {
    const f = TestBed.createComponent(PasoAutorizacion)
    f.componentRef.setInput('entregaInicial', entrega)
    f.detectChanges()
    const c = f.componentInstance
    c['firma'].codigo.set(CODIGO)
    return { f, c }
  }
  /** La entrega ya traída del servidor (doble de `consultarEntrega`). */
  const conEntrega = (c: PasoAutorizacion) => c['consulta'].vista.set(vista() as never)

  it('correcto: trae la entrega, firma sobre su neto y autoriza con solo { evidenciaMfa }, sin Idempotency-Key; dice quién autorizó', async () => {
    const { f, c } = montar()
    const revision = c['revisar']()
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista())
    await revision
    await asentar(f)
    expect(texto(f)).toContain('Neto que se firma')
    expect(c['envio'].estado()).toBe('confirmando')
    c['autorizar']()
    firmarEntrega(http, 'AUTORIZAR_ENTREGA')
    const r = http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`)
    expect(r.request.method).toBe('POST')
    expect(r.request.body).toEqual({ evidenciaMfa: EVIDENCIA })
    expect(r.request.headers.has('Idempotency-Key')).toBe(false)
    r.flush({ entregaId: ENTREGA, estado: 'AUTORIZADA', autorizadaPor: U(1) })
    f.detectChanges()
    expect(texto(f)).toContain('la entrega quedó autorizada')
    expect(texto(f)).toContain('(vos)')
  })

  it('límite: autorizar de nuevo (422 AP-CU22-03) se explica en el campo de la entrega', () => {
    const { f, c } = montar()
    conEntrega(c)
    c['autorizar']()
    firmarEntrega(http, 'AUTORIZAR_ENTREGA')
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`), 422, 'AP-CU22-03')
    f.detectChanges()
    expect(c['errorEntrega']()).toContain('ya no admite el cambio')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })

  it('inválido: sin el permiso se avisa sin ocultar; el 403 del servidor se dice en castellano', () => {
    sesion.abrir('t', ['ENTREGA_EJECUTAR'], 'TESORERIA', U(2))
    const { f, c } = montar()
    expect(texto(f)).toContain('Autorizar es de quien tiene el permiso')
    conEntrega(c)
    c['autorizar']()
    firmarEntrega(http, 'AUTORIZAR_ENTREGA')
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`), 403, 'AP-CU00-03')
    f.detectChanges()
    expect(texto(f)).toContain('No tenés acceso a esta operación')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })
  it('inválido (B-59): sin código no se consulta ni se firma; el error va junto al campo del código', async () => {
    const { f, c } = montar()
    c['firma'].codigo.set('')
    await c['revisar']()
    f.detectChanges()
    expect(texto(f)).toContain('Escribí el código de 6 dígitos')
    http.expectNone(`${GW}/entregas/${ENTREGA}`)
    http.expectNone(`${GW}/sesiones/desafios`)
  })

  it('inválido (B-59): la entrega no se puede traer (503 AP-CU22-20): lo dice, no confirma ni firma', async () => {
    const { f, c } = montar()
    const revision = c['revisar']()
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}`), 503, 'AP-CU22-20')
    await revision
    await asentar(f)
    expect(texto(f)).toContain('sin verla, no se firma')
    expect(c['envio'].estado()).toBe('inactivo')
    http.expectNone(`${GW}/sesiones/desafios`)
  })

  it('inválido (B-59, AP-CU22-14 evidencia de otra entrega o monto): el error va al código y se pide uno nuevo', () => {
    const { f, c } = montar()
    conEntrega(c)
    c['autorizar']()
    firmarEntrega(http, 'AUTORIZAR_ENTREGA')
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`), 422, 'AP-CU22-14')
    f.detectChanges()
    expect(texto(f)).toContain('El código no sirve para esta autorización')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
    expect(c['firma'].codigo()).toBe('')
  })

  it('regresión M1 de REV-15: tras un rechazo firmado vuelve a leer la entrega, muestra el neto vigente y firma sobre él', async () => {
    const { f, c } = montar()
    const revision = c['revisar']()
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista('1180.00'))
    await revision
    c['autorizar']()
    firmarEntrega(http, 'AUTORIZAR_ENTREGA', '1180.00')
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`), 422, 'AP-CU22-14')
    // El servidor ya tiene otro neto: la pantalla lo vuelve a leer sin que nadie reescriba el id.
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista('1250.00'))
    await asentar(f)
    expect(texto(f)).toContain('1.250,00')
    expect(texto(f)).toContain('El neto cambió')
    c['firma'].codigo.set(CODIGO)
    await c['revisar']()
    http.expectNone(`${GW}/entregas/${ENTREGA}`)
    f.detectChanges()
    expect(c['envio'].estado()).toBe('confirmando')
    expect(c['neto']()).toContain('1.250,00')
    c['autorizar']()
    firmarEntrega(http, 'AUTORIZAR_ENTREGA', '1250.00')
    http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`).flush({ entregaId: ENTREGA, estado: 'AUTORIZADA', autorizadaPor: U(1) })
    f.detectChanges()
    expect(texto(f)).toContain('la entrega quedó autorizada')
  })
})
