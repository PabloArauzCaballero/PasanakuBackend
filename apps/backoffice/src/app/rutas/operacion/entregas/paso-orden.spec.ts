import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { ENTREGA, GW, prepararMesa, rechazo, texto, U } from './mesa.apoyo'
import { PasoOrden } from './paso-orden'

/** CU-28 orden de desembolso [UI contra HTTP simulado]: correcto, límite e inválido del contrato. */
describe('Mesa de entrega · [UI contra HTTP simulado] · paso 3 · emitir la orden de desembolso', () => {
  let http: HttpTestingController
  beforeEach(() => {
    ;({ http } = prepararMesa())
  })
  function montar(autorizadaPor: string | null = U(7)) {
    const f = TestBed.createComponent(PasoOrden)
    f.componentRef.setInput('entregaInicial', ENTREGA)
    f.componentRef.setInput('autorizadaPor', autorizadaPor)
    f.detectChanges()
    const c = f.componentInstance
    const llenar = () => {
      c['valores']['proveedorId'].set(U(20))
      c['valores']['cuentaDestinoId'].set(U(21))
      c['glosa'].set('Entrega turno 3')
      c['retenido'].set(true)
    }
    return { f, c, llenar }
  }

  it('correcto: manda el cuerpo exacto con Idempotency-Key y muestra la orden con enlace a la bandeja', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['revisar']()
    expect(c['envio'].estado()).toBe('confirmando')
    expect(c['textoDeConfirmacion']()).toContain(`Cuenta de destino verificada: ${U(21)}`)
    c['emitir']()
    const r = http.expectOne(`${GW}/desembolsos`)
    expect(r.request.body).toEqual({ entregaId: ENTREGA, proveedorId: U(20), cuentaDestinoId: U(21), glosa: 'Entrega turno 3', saldoRetenido: true })
    expect(r.request.headers.get('Idempotency-Key')).toBeTruthy()
    r.flush({ ordenId: U(30), estado: 'CREADA', claveIdempotencia: 'k', intentos: 0, esNueva: true }, { status: 201, statusText: 'Created' })
    f.detectChanges()
    expect(texto(f)).toContain('Orden emitida.')
    expect(texto(f)).toContain(U(30))
    expect(texto(f)).not.toContain('CREADA')
    expect(texto(f)).toContain('Nadie la cierra a mano')
  })

  it('límite: la orden repetida (esNueva=false) no se presenta como otra; glosa de 141 caracteres se marca', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['glosa'].set('x'.repeat(141))
    c['revisar']()
    expect(c['errorDe']('glosa')).toContain('140')
    c['glosa'].set('x'.repeat(140))
    c['revisar']()
    c['emitir']()
    http.expectOne(`${GW}/desembolsos`).flush({ ordenId: U(30), estado: 'CREADA', claveIdempotencia: 'k', intentos: 0, esNueva: false })
    f.detectChanges()
    expect(texto(f)).toContain('ya tenía su orden')
  })

  it('inválido: quien autorizó en esta sesión no puede emitir (separación de funciones) y no sale nada', () => {
    const { f, c, llenar } = montar(U(1))
    llenar()
    f.detectChanges()
    expect(texto(f)).toContain('Quien autoriza no paga')
    c['revisar']()
    expect(c['envio'].estado()).toBe('inactivo')
    http.expectNone(`${GW}/desembolsos`)
  })

  it('inválido: sin saldo retenido no se pide; 422 AP-CU28-02 va al campo de la cuenta, traducido', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['retenido'].set(false)
    c['revisar']()
    expect(c['errorDe']('saldoRetenido')).toContain('retenido')
    http.expectNone(`${GW}/desembolsos`)
    c['retenido'].set(true)
    c['emitir']()
    rechazo(http.expectOne(`${GW}/desembolsos`), 422, 'AP-CU28-02')
    f.detectChanges()
    expect(c['errorDe']('cuentaDestinoId')).toContain('ventana de enfriamiento')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })

  it('límite real: repetir con OTRA clave (409 R-DES-01, una orden viva por entrega) se explica sin mostrar el error crudo', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['emitir']()
    rechazo(http.expectOne(`${GW}/desembolsos`), 409, 'R-DES-01')
    f.detectChanges()
    expect(texto(f)).toContain('ya tiene su orden de desembolso viva')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })
})
