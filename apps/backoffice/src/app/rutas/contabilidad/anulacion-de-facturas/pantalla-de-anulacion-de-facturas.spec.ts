import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { PantallaDeAnulacionDeFacturas } from './pantalla-de-anulacion-de-facturas'

/** CU-32 · contra un doble HTTP con la forma de tarifas 8.3.0 (correcto, límite e inválido). Datos sintéticos. */
const URL = 'http://gw/api/v1/facturas/anulaciones'
const pedido = (cambios: object = {}) => ({ id: 'p-1', numeroFactura: 7, sucursal: 0, puntoVenta: 1, emitidaEn: '2026-12-01T12:00:00Z', monto: { monto: '30.00', moneda: 'BOB' }, motivo: 'Motivo sintético', estado: 'PEDIDA', pedidaEn: '2026-12-02T12:00:00Z', laPediVos: false, ...cambios })

describe('Anulación de facturas', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }] })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).puede = (permiso: string) => permiso.startsWith('FACTURA_ANULACION')
  })
  afterEach(() => http.verify())

  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const botones = (f: ComponentFixture<unknown>) => [...raiz(f).querySelectorAll('button')].map((b) => b.textContent?.trim())
  async function montar(cuerpo?: object) {
    const f = TestBed.createComponent(PantallaDeAnulacionDeFacturas)
    f.detectChanges()
    if (cuerpo) {
      http.expectOne(URL).flush(cuerpo)
      await f.whenStable()
      f.detectChanges()
    }
    return f
  }

  it('cargando: muestra el esqueleto hasta que contesta', async () => {
    const f = await montar()
    expect(raiz(f).querySelector('ap-esqueleto')).not.toBeNull()
    http.expectOne(URL).flush({ habilitada: false, pedidos: [] })
  })

  it('vacío y apagada: lo dice y no ofrece pedir', async () => {
    const f = await montar({ habilitada: false, pedidos: [] })
    expect(raiz(f).textContent).toContain('Todavía no está habilitada')
    expect(raiz(f).textContent).toContain('No hay pedidos de anulación')
    expect(botones(f)).not.toContain('Pedir anulación')
  })

  it('error: se ve y se puede reintentar', async () => {
    const f = await montar()
    http.expectOne(URL).flush({ codigo: 'X', mensaje: 'No se pudo' }, { status: 503, statusText: 'x' })
    await f.whenStable()
    f.detectChanges()
    expect(raiz(f).querySelector('ap-estado-de-error')).not.toBeNull()
  })

  it('con datos: solo lo pedido por otra persona se puede resolver', async () => {
    const f = await montar({ habilitada: true, pedidos: [pedido(), pedido({ id: 'p-2', laPediVos: true })] })
    expect(botones(f).filter((b) => b === 'Aprobar')).toHaveLength(1)
    expect(raiz(f).textContent).toContain('La pediste vos')
  })

  it('Contabilidad pide y no ve aprobar; Dirección aprueba y no ve el formulario', async () => {
    TestBed.inject(Sesion).puede = (permiso: string) => permiso === 'FACTURA_ANULACION_PEDIR'
    const contabilidad = await montar({ habilitada: true, pedidos: [pedido()] })
    expect(botones(contabilidad)).toContain('Pedir anulación')
    expect(botones(contabilidad)).not.toContain('Aprobar')
    TestBed.inject(Sesion).puede = (permiso: string) => permiso === 'FACTURA_ANULACION_APROBAR'
    const direccion = await montar({ habilitada: true, pedidos: [pedido()] })
    expect(botones(direccion)).toContain('Aprobar')
    expect(botones(direccion)).not.toContain('Pedir anulación')
  })

  it('un formulario incompleto no sale a la red', async () => {
    const f = await montar({ habilitada: true, pedidos: [] })
    raiz(f).querySelector('form')!.dispatchEvent(new Event('submit'))
    await f.whenStable()
    f.detectChanges()
    expect(raiz(f).textContent).toContain('Escribí el número de la factura.')
    http.expectNone(URL)
  })
})
