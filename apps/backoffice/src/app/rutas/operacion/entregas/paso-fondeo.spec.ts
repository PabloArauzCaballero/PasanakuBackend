import { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { dinero, ENTREGA, FONDEO, GW, prepararMesa, rechazo, sinRespuesta, texto, U } from './mesa.apoyo'
import { PasoFondeo } from './paso-fondeo'

/** CU-22 fondeo del pozo [UI contra HTTP simulado]: correcto, límite e inválido del contrato. */
describe('Mesa de entrega · [UI contra HTTP simulado] · paso 1 · fondear el pozo', () => {
  let http: HttpTestingController
  beforeEach(() => {
    ;({ http } = prepararMesa())
  })
  function montar() {
    const f = TestBed.createComponent(PasoFondeo)
    f.detectChanges()
    const c = f.componentInstance
    const llenar = (fecha = '2026-12-15', metodo: string | null = 'TRANSFERENCIA_BANCARIA') => {
      ;(['grupoId', 'periodoId', 'turnoId', 'cupoId', 'beneficiarioId'] as const).forEach((id, i) => c['valores'][id].set(U(10 + i)))
      c['metodo'].set(metodo)
      c['fecha'].set(fecha)
    }
    return { f, c, llenar }
  }

  it('correcto: revisar abre la confirmación SIN pedir nada; confirmar manda solo identificadores con Idempotency-Key y muestra el detalle en decimal exacto', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['revisar']()
    f.detectChanges()
    http.expectNone(`${GW}/entregas/pozo-completo`)
    expect(c['envio'].estado()).toBe('confirmando')
    c['fondear']()
    expect(c['envio'].bloqueado()).toBe(true)
    c['fondear']() // doble envío: el segundo no sale
    const r = http.expectOne(`${GW}/entregas/pozo-completo`)
    expect(r.request.body).toEqual({ grupoId: U(10), periodoId: U(11), turnoId: U(12), cupoId: U(13), beneficiarioId: U(14), metodoDesembolso: 'TRANSFERENCIA_BANCARIA', fechaProgramada: '2026-12-15' })
    expect(r.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    r.flush(FONDEO, { status: 201, statusText: 'Created' })
    f.detectChanges()
    expect(texto(f)).toContain('Fondeo registrado.')
    expect(texto(f)).toContain('Pozo del turno (bolsa bruta)')
    expect(texto(f)).toContain('Bs 1.200,00')
    expect(texto(f)).not.toContain('Cubierto por la empresa')
    expect(texto(f)).toContain(ENTREGA)
  })

  it('límite: CON_PENDIENTE avisa la deuda conservada y el reintento idempotente (esNuevo=false) no se presenta como nuevo', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['fondear']()
    http.expectOne(`${GW}/entregas/pozo-completo`).flush({ ...FONDEO, estado: 'CON_PENDIENTE', confirmado: dinero('1050.00'), pendiente: dinero('150.00'), esNuevo: false })
    f.detectChanges()
    expect(texto(f)).toContain('ya estaba fondeado')
    expect(texto(f)).toContain('Falta plata')
    expect(texto(f)).toContain('Bs 150,00')
  })

  it('límite: sin respuesta (0) no es «no pasó» — se conserva lo escrito y el reintento sale con la MISMA clave', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['fondear']()
    const primera = http.expectOne(`${GW}/entregas/pozo-completo`)
    const clave = primera.request.headers.get('Idempotency-Key')
    sinRespuesta(primera)
    f.detectChanges()
    expect(c['envio'].estado()).toBe('sinConfirmar')
    expect(c['valores']['grupoId']()).toBe(U(10))
    c['fondear']()
    expect(http.expectOne(`${GW}/entregas/pozo-completo`).request.headers.get('Idempotency-Key')).toBe(clave)
  })

  it('inválido: identificadores, método y fecha mal formados se marcan en su campo y no sale nada', () => {
    const { f, c, llenar } = montar()
    llenar('2026-02-30', null)
    c['valores']['cupoId'].set('no-es-uuid')
    c['revisar']()
    f.detectChanges()
    http.expectNone(`${GW}/entregas/pozo-completo`)
    expect(c['errorDe']('cupoId')).toContain('8-4-4-4-12')
    expect(c['errorDe']('grupoId')).toBe('')
    expect(c['errorMetodo']()).toContain('Elegí')
    expect(c['errorFecha']()).toContain('fecha válida')
  })

  it('inválido: 422 AP-CU22-07 va al campo «Periodo», traducido, y lo escrito se conserva', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['fondear']()
    rechazo(http.expectOne(`${GW}/entregas/pozo-completo`), 422, 'AP-CU22-07')
    f.detectChanges()
    expect(c['errorDe']('periodoId')).toContain('no es de ese grupo')
    expect(texto(f)).not.toContain('CRUDO-DEL-SERVIDOR')
    expect(c['valores']['periodoId']()).toBe(U(11))
  })

  it('inválido: importes en monedas distintas no se dibujan como un desglose engañoso', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['fondear']()
    http.expectOne(`${GW}/entregas/pozo-completo`).flush({ ...FONDEO, pendiente: dinero('0.00', 'USD') })
    f.detectChanges()
    expect((f.nativeElement as HTMLElement).querySelector('ap-desglose-de-cobro')).toBeNull()
  })

  it('R4-18: al corregir un campo su error local desaparece; el resto sigue marcado', () => {
    const { f, c } = montar()
    c['revisar']()
    expect(c['errorDe']('grupoId')).toContain('8-4-4-4-12')
    c['escribir']('grupoId', U(10))
    c['elegirMetodo']('QR_ENVIO')
    f.detectChanges()
    expect(c['errorDe']('grupoId')).toBe('')
    expect(c['errorMetodo']()).toBe('')
    expect(c['errorDe']('cupoId')).toContain('8-4-4-4-12')
  })

  it('R4-17: «volver a fondear» con faltante es una escritura: pide confirmación y dice qué cambia, sin pedir nada antes', () => {
    const { f, c, llenar } = montar()
    llenar()
    c['fondear']()
    http.expectOne(`${GW}/entregas/pozo-completo`).flush({ ...FONDEO, estado: 'CON_PENDIENTE', pendiente: dinero('150.00') })
    f.detectChanges()
    ;(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('ap-boton button').forEach((b) => b.textContent?.includes('Volver a fondear') && b.click())
    f.detectChanges()
    http.expectNone(`${GW}/entregas/pozo-completo`)
    expect(c['envio'].estado()).toBe('confirmando')
    expect(texto(f)).toContain('Esto NO es una consulta')
  })
})
