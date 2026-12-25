import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { legible, normalizar, validarPedido, type CotizacionManual, type CotizacionesDelDolar } from '../dominio/cu30-cotizacion-del-dolar'
import { PantallaDeCotizacionDelDolar } from './pantalla-de-cotizacion-del-dolar'
import { textosCotizacion as T } from './textos-cotizacion'

/** Condición 102 · contra un doble HTTP con la forma de tarifas 6.4.0 (correcto, límite e inválido). Datos sintéticos. */
const GW = 'http://gw/api/v1'
const URL = `${GW}/tarifas/cotizaciones-del-dolar`
const manual = (cambios: object = {}) => ({ id: 'c-1', fecha: '2026-12-24', bolivianosPorDolar: '6.970000', fuenteNombre: 'Boletín impreso', fuenteUrl: 'https://ejemplo.invalid/b', estado: 'PEDIDA', pedidaPor: 'p-1', pedidaEn: '2026-12-24T12:00:00Z', laPediVos: false, ...cambios }) as unknown as CotizacionManual
const datos = (cargadas: CotizacionManual[], sirveHasta = '2999-01-01') => ({ oficial: { fecha: '2026-12-20', bolivianosPorDolar: '12.10', sirveHasta }, cargadas }) as CotizacionesDelDolar

describe('PantallaDeCotizacionDelDolar [UI con API simulada]', () => {
  let http: HttpTestingController

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
  })

  async function estable(f: ComponentFixture<unknown>): Promise<void> {
    await f.whenStable()
    f.detectChanges()
  }
  async function montar(d: CotizacionesDelDolar): Promise<ComponentFixture<PantallaDeCotizacionDelDolar>> {
    const f = TestBed.createComponent(PantallaDeCotizacionDelDolar)
    f.detectChanges()
    http.expectOne(URL).flush(d)
    await estable(f)
    return f
  }
  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const texto = (f: ComponentFixture<unknown>) => raiz(f).textContent ?? ''
  const boton = (f: ComponentFixture<unknown>, nombre: string) => [...raiz(f).querySelectorAll('button')].filter((b) => b.textContent?.trim() === nombre)
  async function tocar(f: ComponentFixture<unknown>, nombre: string, cual = 0): Promise<void> {
    boton(f, nombre)[cual]!.click()
    await estable(f)
  }
  async function escribir(f: ComponentFixture<unknown>, etiqueta: string, valor: string): Promise<void> {
    const label = [...raiz(f).querySelectorAll('label')].find((l) => l.textContent?.includes(etiqueta))!
    const campo = raiz(f).querySelector<HTMLInputElement | HTMLTextAreaElement>(`#${label.htmlFor}`)!
    campo.value = valor
    campo.dispatchEvent(new Event('input'))
    await estable(f)
  }

  it('correcto: muestra la oficial y hasta cuándo sirve; con una vigente no avisa nada', async () => {
    const f = await montar(datos([]))
    expect(texto(f)).toContain('12,10')
    expect(texto(f)).not.toContain(T.consecuencia)
    expect(texto(f)).toContain(T.vacio)
  })

  it('límite: vencida o sin ninguna, dice que las operaciones quedan sin medir', async () => {
    expect(texto(await montar(datos([], '2020-01-01')))).toContain(T.vencida)
    const f = await montar({ cargadas: [] } as unknown as CotizacionesDelDolar)
    expect(texto(f)).toContain(T.sinOficial)
    expect(texto(f)).toContain(T.consecuencia)
    expect(texto(f)).not.toContain(T.vencida)
  })

  it('correcto: pide con la coma de acá, una sola vez y con clave de idempotencia', async () => {
    const f = await montar(datos([]))
    await tocar(f, T.pedir)
    await escribir(f, T.campos.fecha, '2026-12-24')
    await escribir(f, T.campos.valor, '6,97')
    await escribir(f, T.campos.fuente, 'Boletín impreso')
    await escribir(f, T.campos.enlace, 'https://ejemplo.invalid/b')
    boton(f, T.enviar)[0]!.click()
    boton(f, T.enviar)[0]?.click()
    const pedido = http.expectOne({ method: 'POST', url: URL })
    expect(pedido.request.body).toEqual({ fecha: '2026-12-24', bolivianosPorDolar: '6.97', fuenteNombre: 'Boletín impreso', fuenteUrl: 'https://ejemplo.invalid/b' })
    expect(pedido.request.headers.has('Idempotency-Key')).toBe(true)
    pedido.flush(manual())
    http.expectOne(URL).flush(datos([manual({ laPediVos: true })]))
    await estable(f)
    expect(texto(f)).toContain(T.pedida)
    expect(texto(f)).toContain(T.laPediste)
    expect(boton(f, T.autorizar)).toHaveLength(0)
  })

  it('inválido: marca cada campo y no llama; el rechazo del servidor queda en la fecha y lo escrito no se pierde', async () => {
    const f = await montar(datos([]))
    await tocar(f, T.pedir)
    await tocar(f, T.enviar)
    for (const e of [T.errores.bolivianosPorDolar, T.errores.fuenteNombre, T.errores.fuenteUrl]) expect(texto(f)).toContain(e)
    http.expectNone({ method: 'POST', url: URL })
    await escribir(f, T.campos.valor, '6,97')
    await escribir(f, T.campos.fuente, 'Boletín impreso')
    await escribir(f, T.campos.enlace, 'https://ejemplo.invalid/b')
    await tocar(f, T.enviar)
    http.expectOne({ method: 'POST', url: URL }).flush({ codigo: 'AP-CU30-08', mensaje: 'x', trazaId: 't' }, { status: 422, statusText: 'x' })
    await estable(f)
    expect(texto(f)).toContain('Ese día ya tiene la cotización oficial')
    expect([...raiz(f).querySelectorAll('input')].map((i) => i.value)).toContain('6,97')
  })

  it('correcto: otra persona autoriza después de confirmar', async () => {
    const f = await montar(datos([manual()]))
    await tocar(f, T.autorizar)
    expect(texto(f)).toContain('Abrí la fuente y compará')
    await tocar(f, T.autorizar, boton(f, T.autorizar).length - 1)
    http.expectOne({ method: 'POST', url: `${URL}/c-1/autorizacion` }).flush(manual({ estado: 'AUTORIZADA' }))
    http.expectOne(URL).flush(datos([manual({ estado: 'AUTORIZADA', resueltaEn: '2026-12-24T13:00:00Z' })]))
    await estable(f)
    expect(texto(f)).toContain(T.autorizada)
    expect(raiz(f).querySelectorAll('.lista button')).toHaveLength(0)
  })

  it('inválido: el rechazo exige motivo; si otra persona resolvió antes, lo dice y actualiza', async () => {
    const f = await montar(datos([manual()]))
    await tocar(f, T.rechazar)
    await tocar(f, T.rechazar, boton(f, T.rechazar).length - 1)
    expect(texto(f)).toContain(T.motivoCorto)
    await escribir(f, T.motivo, 'No coincide con el boletín')
    await tocar(f, T.rechazar, boton(f, T.rechazar).length - 1)
    const pedido = http.expectOne({ method: 'POST', url: `${URL}/c-1/rechazo` })
    expect(pedido.request.body).toEqual({ motivo: 'No coincide con el boletín' })
    pedido.flush({ codigo: 'AP-CU30-11', mensaje: 'x', trazaId: 't' }, { status: 422, statusText: 'x' })
    http.expectOne(URL).flush(datos([manual({ estado: 'AUTORIZADA' })]))
    await estable(f)
    expect(texto(f)).toContain('Otra persona ya resolvió ese pedido')
  })

  it('error al cargar: ofrece volver a intentar', async () => {
    const f = TestBed.createComponent(PantallaDeCotizacionDelDolar)
    f.detectChanges()
    http.expectOne(URL).flush({ codigo: 'AP-INT-01', mensaje: 'x', trazaId: 't' }, { status: 500, statusText: 'x' })
    await estable(f)
    await tocar(f, 'Volver a intentar')
    http.expectOne(URL).flush(datos([]))
    await estable(f)
    expect(texto(f)).toContain('12,10')
  })

  it('dominio: normaliza, valida y muestra el valor sin ceros de relleno', () => {
    expect(legible('6.970000')).toBe('6,97')
    expect(legible('7')).toBe('7,00')
    expect(legible('6.912345')).toBe('6,912345')
    const p = normalizar({ fecha: '2026-12-24', bolivianosPorDolar: ' 6,97 ', fuenteNombre: ' abc ', fuenteUrl: 'http://x' })
    expect(validarPedido(p, T.errores)).toEqual({ fuenteUrl: T.errores.fuenteUrl })
    expect(validarPedido({ ...p, bolivianosPorDolar: '0.00', fuenteUrl: 'https://x' }, T.errores)).toEqual({ bolivianosPorDolar: T.errores.bolivianosPorDolar })
  })
})
