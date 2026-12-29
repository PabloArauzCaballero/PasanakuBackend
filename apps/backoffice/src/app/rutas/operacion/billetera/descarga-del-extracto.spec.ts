import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { DescargaDelExtracto } from './descarga-del-extracto'

const CUENTA = '11111111-1111-4111-8111-111111111111'
const URL_DEL_EXTRACTO = 'http://gw/api/v1/extractos'

describe('DescargaDelExtracto', () => {
  let http: HttpTestingController
  let fixture: ComponentFixture<DescargaDelExtracto>
  let guardados: string[]

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
    })
    http = TestBed.inject(HttpTestingController)
    guardados = []
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: () => undefined }))
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      guardados.push(this.download)
    })
    fixture = TestBed.createComponent(DescargaDelExtracto)
    fixture.componentRef.setInput('cuentaId', CUENTA)
    fixture.detectChanges()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  const raiz = () => fixture.nativeElement as HTMLElement
  const enviar = async () => {
    raiz().querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await fixture.whenStable()
  }
  const elegirMotivo = async (valor: string) => {
    const lista = raiz().querySelector('select')!
    lista.value = valor
    lista.dispatchEvent(new Event('change'))
    await fixture.whenStable()
  }
  const rechaza = async (cuerpo: string, status: number) => {
    http.expectOne(URL_DEL_EXTRACTO).flush(new Blob([cuerpo]), { status, statusText: 'x' })
    await vi.waitFor(() => expect(raiz().querySelector('ap-alerta')).not.toBeNull())
  }

  it('sin motivo no pide nada y lo dice en el campo', async () => {
    await enviar()
    http.expectNone(URL_DEL_EXTRACTO)
    expect(raiz().querySelector('ap-lista-de-opciones [role="alert"]')?.textContent).toContain('por qué')
  })

  it('con motivo pide ese período, una sola vez, y guarda el archivo que llegó', async () => {
    await elegirMotivo('RECLAMO')
    await enviar()
    await enviar()
    const pedido = http.expectOne(URL_DEL_EXTRACTO)
    expect(pedido.request.body).toMatchObject({ cuentaBilleteraId: CUENTA, formato: 'PDF', motivo: 'RECLAMO' })
    pedido.flush(new Blob(['%PDF-']))
    await fixture.whenStable()
    expect(guardados).toHaveLength(1)
    expect(guardados[0]).toMatch(/^extracto-aportaya-\d{4}-\d{2}-01-a-\d{4}-\d{2}-\d{2}\.pdf$/)
    expect(raiz().querySelector('[role="status"]')?.textContent).toContain('Listo')
  })

  it('al pasar a otra billetera no arrastra el motivo ni el resultado de la anterior', async () => {
    await elegirMotivo('RECLAMO')
    await enviar()
    http.expectOne(URL_DEL_EXTRACTO).flush(new Blob(['%PDF-']))
    await fixture.whenStable()
    fixture.componentRef.setInput('cuentaId', '22222222-2222-4222-8222-222222222222')
    await fixture.whenStable()
    expect(raiz().querySelector('[role="status"]')?.textContent?.trim()).toBe('')
    await enviar()
    http.expectNone(URL_DEL_EXTRACTO)
    expect(raiz().querySelector('ap-lista-de-opciones [role="alert"]')?.textContent).toContain('por qué')
  })

  it('el rechazo llega como archivo y se lee igual: dice qué pasó y conserva lo elegido', async () => {
    await elegirMotivo('CONTROL_INTERNO')
    await enviar()
    await rechaza('{"codigo":"AP-CU15-08","mensaje":"crudo","trazaId":"traza-1"}', 503)
    expect(raiz().textContent).toContain('nombre del titular')
    expect(raiz().textContent).toContain('traza-1')
    expect(raiz().textContent).not.toContain('crudo')
    expect(raiz().querySelector('select')!.value).toBe('CONTROL_INTERNO')
    expect(guardados).toHaveLength(0)
    await enviar()
    http.expectOne(URL_DEL_EXTRACTO).flush(new Blob(['x']))
  })

  it('un error ilegible, de un intermediario, no rompe la pantalla', async () => {
    await elegirMotivo('RECLAMO')
    await enviar()
    await rechaza('<html>502</html>', 502)
    expect(raiz().textContent).toContain('no está disponible')
  })

  it('sin violaciones de accesibilidad, con y sin errores', async () => {
    expect(await axe(raiz())).toHaveNoViolations()
    await enviar()
    expect(await axe(raiz())).toHaveNoViolations()
  })
})
