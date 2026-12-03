import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, CODIGO, ENTREGA, EVIDENCIA, firmarEntrega, GW, prepararMesa, rechazo, texto, U, vista } from './mesa.apoyo'
import { PasoOrden } from './paso-orden'

/**
 * CU-28 orden de desembolso [UI contra HTTP simulado]: correcto, límite e inválido del contrato. B-59: la orden se firma
 * con step-up v2 atado a la entrega y a su neto, **contra doble** de entregas 2.10.0 e identidad 1.2.0 (regla 65).
 */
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
      c['firma'].codigo.set(CODIGO)
    }
    /** La entrega ya traída del servidor (doble de `consultarEntrega`). */
    const conEntrega = () => c['consulta'].vista.set(vista() as never)
    return { f, c, llenar, conEntrega }
  }

  it('correcto: trae la entrega, firma sobre su neto y manda el cuerpo exacto con Idempotency-Key; muestra la orden con enlace a la bandeja', async () => {
    const { f, c, llenar } = montar()
    llenar()
    const revision = c['revisar']()
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista())
    await revision
    await asentar(f)
    expect(texto(f)).toContain('Neto que se firma')
    expect(c['envio'].estado()).toBe('confirmando')
    expect(c['textoDeConfirmacion']()).toContain(`Cuenta de destino verificada: ${U(21)}`)
    expect(c['textoDeConfirmacion']()).toContain('1.180,00')
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO')
    const r = http.expectOne(`${GW}/desembolsos`)
    expect(r.request.body).toEqual({ entregaId: ENTREGA, proveedorId: U(20), cuentaDestinoId: U(21), glosa: 'Entrega turno 3', evidenciaMfa: EVIDENCIA })
    expect(r.request.headers.get('Idempotency-Key')).toBeTruthy()
    r.flush({ ordenId: U(30), estado: 'CREADA', claveIdempotencia: 'k', intentos: 0, esNueva: true }, { status: 201, statusText: 'Created' })
    f.detectChanges()
    expect(texto(f)).toContain('Orden emitida.')
    expect(texto(f)).toContain(U(30))
    expect(texto(f)).not.toContain('CREADA')
    expect(texto(f)).toContain('Nadie la cierra a mano')
  })

  it('límite: la orden repetida (esNueva=false) no se presenta como otra; glosa de 141 caracteres se marca', async () => {
    const { f, c, llenar, conEntrega } = montar()
    llenar()
    conEntrega()
    c['glosa'].set('x'.repeat(141))
    await c['revisar']()
    expect(c['errorDe']('glosa')).toContain('140')
    c['glosa'].set('x'.repeat(140))
    await c['revisar']()
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO')
    http.expectOne(`${GW}/desembolsos`).flush({ ordenId: U(30), estado: 'CREADA', claveIdempotencia: 'k', intentos: 0, esNueva: false })
    f.detectChanges()
    expect(texto(f)).toContain('ya tenía su orden')
  })

  it('inválido: quien autorizó en esta sesión no puede emitir (separación de funciones) y no sale nada', async () => {
    const { f, c, llenar } = montar(U(1))
    llenar()
    f.detectChanges()
    expect(texto(f)).toContain('Quien autoriza no paga')
    await c['revisar']()
    expect(c['envio'].estado()).toBe('inactivo')
    http.expectNone(`${GW}/desembolsos`)
  })

  it('B4 de REV-15: no hay casilla de saldo retenido (ignorado desde 2.3.0) ni se manda; 422 AP-CU28-02 va al campo de la cuenta', async () => {
    const { f, c, llenar, conEntrega } = montar()
    llenar()
    conEntrega()
    expect((f.nativeElement as HTMLElement).querySelector('ap-casilla')).toBeNull()
    expect(texto(f)).not.toContain('retenido')
    await c['revisar']()
    expect(c['envio'].estado()).toBe('confirmando')
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO')
    const r = http.expectOne(`${GW}/desembolsos`)
    expect(Object.hasOwn(r.request.body, 'saldoRetenido')).toBe(false)
    rechazo(r, 422, 'AP-CU28-02')
    f.detectChanges()
    expect(c['errorDe']('cuentaDestinoId')).toContain('ventana de enfriamiento')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })

  it('límite real: repetir con OTRA clave (409 R-DES-01, una orden viva por entrega) se explica sin mostrar el error crudo', () => {
    const { f, c, llenar, conEntrega } = montar()
    llenar()
    conEntrega()
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO')
    rechazo(http.expectOne(`${GW}/desembolsos`), 409, 'R-DES-01')
    f.detectChanges()
    expect(texto(f)).toContain('ya tiene su orden de desembolso viva')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
  })

  it('regresión M1 de REV-15: un rechazo firmado relee la entrega; con el neto cambiado la nueva firma va sobre el vigente', async () => {
    const { f, c, llenar } = montar()
    llenar()
    const revision = c['revisar']()
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista('1180.00'))
    await revision
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO', '1180.00')
    rechazo(http.expectOne(`${GW}/desembolsos`), 422, 'AP-CU28-11')
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista('990.50'))
    await asentar(f)
    expect(texto(f)).toContain('El neto cambió')
    c['firma'].codigo.set(CODIGO)
    await c['revisar']()
    http.expectNone(`${GW}/entregas/${ENTREGA}`)
    expect(c['textoDeConfirmacion']()).toContain('990,50')
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO', '990.50')
    expect(http.expectOne(`${GW}/desembolsos`).request.body.evidenciaMfa).toBe(EVIDENCIA)
  })

  it('límite M1: si el servidor devuelve el mismo neto al releer, no hay aviso de cambio; sin respuesta (503) no se relee', async () => {
    const { f, c, llenar, conEntrega } = montar()
    llenar()
    conEntrega()
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO')
    rechazo(http.expectOne(`${GW}/desembolsos`), 503, 'AP-CU28-99')
    http.expectNone(`${GW}/entregas/${ENTREGA}`)
    expect(c['envio'].estado()).toBe('sinConfirmar')
    c['emitir']()
    rechazo(http.expectOne(`${GW}/desembolsos`), 422, 'AP-CU28-10')
    http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista())
    await asentar(f)
    expect(texto(f)).toContain('Neto que se firma')
    expect(texto(f)).not.toContain('El neto cambió')
  })

  it('B1 de REV-15: con evidencia pendiente (503 sin respuesta) los campos de la orden quedan bloqueados para que el reintento sea idéntico', () => {
    const { f, c, llenar, conEntrega } = montar()
    llenar()
    conEntrega()
    f.detectChanges()
    const campos = () => [...(f.nativeElement as HTMLElement).querySelectorAll('form input:not([inputmode="numeric"]), form textarea')]
    expect(campos().some((e) => !e.matches(':disabled'))).toBe(true)
    c['emitir']()
    firmarEntrega(http, 'EMITIR_DESEMBOLSO')
    rechazo(http.expectOne(`${GW}/desembolsos`), 503, 'AP-CU28-99')
    f.detectChanges()
    expect(campos().length).toBeGreaterThan(0)
    expect(campos().every((e) => e.matches(':disabled'))).toBe(true)
  })
})
