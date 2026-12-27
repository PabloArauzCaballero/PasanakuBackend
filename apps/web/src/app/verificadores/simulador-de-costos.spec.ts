import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { type ComponentFixture, TestBed } from '@angular/core/testing'
import { ejemploDe } from '@aportaya/simulado'
import { DineroMonedaEnum, type SimulacionDeCosto } from 'clientes/angular/tarifas'
import { beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../nucleo/gateway'
import { erroresInterceptor } from '../nucleo/errores.interceptor'
import { SimuladorDeCostos } from './simulador-de-costos'

const bob = (monto: string) => ({ monto, moneda: DineroMonedaEnum.Bob })
const con = (cambios: Partial<SimulacionDeCosto>) => ({ ...(ejemploDe('tarifas', 'consultarCostoDeOperacion', 'ok').cuerpo as object), ...cambios })

const URL = 'http://gw/api/v1/comisiones/costo'

describe('SimuladorDeCostos', () => {
  let http: HttpTestingController
  let fixture: ComponentFixture<SimuladorDeCostos>
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? ''
  const uno = <T extends HTMLElement>(s: string) => fixture.nativeElement.querySelector(s) as T

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
    })
    http = TestBed.inject(HttpTestingController)
    fixture = TestBed.createComponent(SimuladorDeCostos)
    fixture.detectChanges()
  })

  function pedir(monto: string, operacion = 0): void {
    uno<HTMLSelectElement>('#operacion').selectedIndex = operacion
    uno('#operacion').dispatchEvent(new Event('change'))
    uno<HTMLInputElement>('#monto').value = monto
    uno('#monto').dispatchEvent(new Event('input'))
    uno('form').dispatchEvent(new Event('submit'))
    fixture.detectChanges()
  }

  it('vacío antes de cotizar: dice qué hacer y no pide nada', () => {
    expect(texto()).toContain('Elegí una operación y un monto para ver cuánto cuesta.')
    http.expectNone(() => true)
  })

  it.each([
    [0, 'RECARGA_ACREDITADA'],
    [1, 'RETIRO_EJECUTADO'],
  ])('operación %i: pregunta el costo del hecho %s, sin sesión y sin guardar nada', (operacion, hecho) => {
    pedir('1500,5', operacion)
    const { request } = http.expectOne((r) => r.url === URL)
    expect(request.method).toBe('GET')
    expect(request.headers.has('Authorization')).toBe(false)
    expect(request.headers.has('Idempotency-Key')).toBe(false)
    expect(request.params.get('hecho')).toBe(hecho)
    expect(request.params.get('monto')).toBe('1500.50')
    expect(request.params.get('moneda')).toBe('BOB')
  })

  it('cargando: lo anuncia y no deja enviar dos veces', () => {
    pedir('1500')
    expect(uno('[role="status"]').getAttribute('aria-label')).toBe('Calculando el costo')
    expect(uno<HTMLButtonElement>('button[type="submit"]').disabled).toBe(true)
  })

  it('con costo: muestra lo que contestó el tarifario, sin recalcularlo', async () => {
    pedir('5000')
    http.expectOne(() => true).flush(con({ montoComision: bob('13.27'), montoImpuesto: bob('1.73'), montoTotal: bob('15.00') }))
    await fixture.whenStable()
    expect(texto()).toContain('Comisión: Bs 13.27 + Bs 1.73 de impuesto = Bs 15.00 en total.')
  })

  it('solo dice que no tiene costo si el tarifario contestó un total de cero', async () => {
    pedir('5000', 1)
    http.expectOne(() => true).flush(con({ montoComision: bob('0.00'), montoImpuesto: bob('0.00'), montoTotal: bob('0.00'), desglose: [] }))
    await fixture.whenStable()
    expect(texto()).toContain('Retirar saldo no tiene costo')
  })

  it.each([
    ['sin tarifa', 422, 'AP-CU30-01'],
    ['pedido rechazado', 400, 'AP-VAL-01'],
    ['sin tarifario', 422, 'AP-CU30-02'],
    ['demasiados pedidos', 429, undefined],
    ['servicio caído', 503, undefined],
  ])('%s: dice que no pudo y nunca que es gratis', async (_caso, status, codigo) => {
    pedir('5000')
    http.expectOne(() => true).flush({ codigo }, { status, statusText: 'x' })
    await fixture.whenStable()
    noPudo()
  })

  it('sin respuesta: dice que no pudo, y reintentar vuelve a preguntar', async () => {
    pedir('5000')
    http.expectOne(() => true).error(new ProgressEvent('error'))
    await fixture.whenStable()
    noPudo()
    uno<HTMLButtonElement>('ap-estado-de-error button').click()
    fixture.detectChanges()
    http.expectOne((r) => r.url === URL).flush(con({ montoTotal: bob('15.00') }))
    await fixture.whenStable()
    expect(texto()).toContain('Bs 15.00')
    expect(texto()).not.toContain('No pudimos calcularlo ahora')
  })

  it('cambiar el monto o la operación quita el costo anterior', async () => {
    pedir('5000')
    http.expectOne(() => true).flush(con({ montoTotal: bob('15.00') }))
    await fixture.whenStable()
    uno<HTMLSelectElement>('#operacion').selectedIndex = 1
    uno('#operacion').dispatchEvent(new Event('change'))
    await fixture.whenStable()
    expect(texto()).not.toContain('Bs 15.00')
    expect(texto()).toContain('Monto a retirar')
  })

  it('monto inválido: el error queda atado al campo, conserva lo escrito y no pide nada', () => {
    pedir('0')
    const monto = uno<HTMLInputElement>('#monto')
    expect(monto.getAttribute('aria-invalid')).toBe('true')
    expect(uno(`#${monto.getAttribute('aria-describedby')}`).textContent).toContain('mayor que cero')
    expect(monto.value).toBe('0')
    http.expectNone(() => true)
  })

  function noPudo(): void {
    expect(texto()).toContain('No pudimos calcularlo ahora')
    expect(texto()).not.toMatch(/no tiene comisión|no tiene costo con|gratis|sesión|Comisión: Bs/i)
    expect(uno<HTMLInputElement>('#monto').value).toBe('5000')
  }
})
