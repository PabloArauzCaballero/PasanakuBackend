import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import type { Sesion } from '../../../nucleo/sesion'
import { ENTREGA, GW, prepararMesa, rechazo, texto, U } from './mesa.apoyo'
import { PasoAutorizacion } from './paso-autorizacion'

/** CU-22 autorización [UI contra HTTP simulado]: correcto, límite e inválido del contrato. */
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
    return { f, c: f.componentInstance }
  }

  it('correcto: autoriza la entrega del enlace, sin cuerpo y sin Idempotency-Key, y dice quién autorizó', () => {
    const { f, c } = montar()
    c['revisar']()
    c['autorizar']()
    const r = http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`)
    expect(r.request.method).toBe('POST')
    expect(r.request.body).toBeNull()
    expect(r.request.headers.has('Idempotency-Key')).toBe(false)
    r.flush({ entregaId: ENTREGA, estado: 'AUTORIZADA', autorizadaPor: U(1) })
    f.detectChanges()
    expect(texto(f)).toContain('la entrega quedó autorizada')
    expect(texto(f)).toContain('(vos)')
  })

  it('límite: autorizar de nuevo (422 AP-CU22-03) se explica en el campo de la entrega', () => {
    const { f, c } = montar()
    c['autorizar']()
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`), 422, 'AP-CU22-03')
    f.detectChanges()
    expect(c['errorEntrega']()).toContain('ya no admite el cambio')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })

  it('inválido: sin el permiso se avisa sin ocultar; el 403 del servidor se dice en castellano', () => {
    sesion.abrir('t', ['ENTREGA_EJECUTAR'], 'TESORERIA', U(2))
    const { f, c } = montar()
    expect(texto(f)).toContain('Autorizar es de quien tiene el permiso')
    c['autorizar']()
    rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`), 403, 'AP-CU00-03')
    f.detectChanges()
    expect(texto(f)).toContain('No tenés acceso a esta operación')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })
})
