import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter, Router, UrlSerializer } from '@angular/router'
import { ejemploDe } from '@aportaya/simulado'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../nucleo/errores.interceptor'
import { DireccionesRotas } from '../nucleo/direcciones-rotas'
import { GATEWAY } from '../nucleo/gateway'
import { ComprobadorDeExtracto, huellaDe } from './comprobador-de-extracto'

const CODIGO = 'AP15T-5N9KZ-2RMM9-SNA0F'
const URL_DE_COMPROBACION = 'http://gw/api/v1/extractos/comprobacion'

/** CU-15 — lo que ve quien recibe un extracto. */
describe('ComprobadorDeExtracto', () => {
  let http: HttpTestingController
  let fixture: ComponentFixture<ComprobadorDeExtracto>

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }, provideRouter([{ path: '**', children: [] }]), { provide: UrlSerializer, useClass: DireccionesRotas }],
    })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => window.history.replaceState(null, '', window.location.pathname))

  const llegarCon = (codigo: string) => TestBed.inject(Router).navigateByUrl(`/comprobar-extracto#${codigo}`)
  const texto = () => (fixture.nativeElement as HTMLElement).textContent ?? ''

  function abrir(): void {
    fixture = TestBed.createComponent(ComprobadorDeExtracto)
    fixture.autoDetectChanges()
  }

  async function escribir(codigo: string): Promise<void> {
    const campo = fixture.nativeElement.querySelector('input') as HTMLInputElement
    campo.value = codigo
    campo.dispatchEvent(new Event('input'))
    ;(fixture.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'))
    await Promise.resolve()
    TestBed.tick()
  }

  async function responder(cuerpo: object): Promise<void> {
    http.expectOne(URL_DE_COMPROBACION).flush(cuerpo)
    await fixture.whenStable()
  }

  async function elegir(contenido: string, esperado: string): Promise<void> {
    const entrada = fixture.nativeElement.querySelector('input[type=file]') as HTMLInputElement
    Object.defineProperty(entrada, 'files', { configurable: true, value: [new File([contenido], 'extracto.pdf')] })
    entrada.dispatchEvent(new Event('change'))
    await expect.poll(texto).toContain(esperado)
  }

  it('otro QR en la misma pestaña: comprueba el nuevo y también lo saca de la dirección', async () => {
    abrir()
    for (const codigo of [CODIGO, 'BP15T-5N9KZ-2RMM9-SNA0F']) {
      await llegarCon(codigo)
      await expect.poll(() => TestBed.inject(Router).url).toBe('/comprobar-extracto')
      expect(window.location.hash).toBe('')
      TestBed.tick()

      const pedido = http.expectOne(URL_DE_COMPROBACION)
      expect(pedido.request.body).toEqual({ codigo })
      pedido.flush(ejemploDe('nucleo-financiero', 'comprobarExtracto', 'ok').cuerpo as object)
      await fixture.whenStable()
    }
  })

  it('pegado desde un PDF, con guion largo: se comprueba, no se rechaza por el largo', async () => {
    abrir()
    await escribir(CODIGO.replaceAll('-', '–'))
    http.expectOne(URL_DE_COMPROBACION)
    expect(texto()).not.toContain('20 letras y números. Fijate')
  })

  it('auténtico: dice cuándo se emitió y de qué período, y avisa que el código no asegura los importes', async () => {
    abrir()
    await escribir(CODIGO)
    await responder(ejemploDe('nucleo-financiero', 'comprobarExtracto', 'ok').cuerpo as object)

    expect(texto()).toContain('emitido por AportaYa')
    expect(texto()).toContain('del 1 nov 2026 al 30 nov 2026')
    expect(texto()).toContain('El código no lo asegura')
  })

  it('inexistente: no lo da por válido ni ofrece comparar un archivo', async () => {
    abrir()
    await escribir(CODIGO)
    await responder(ejemploDe('nucleo-financiero', 'comprobarExtracto', 'vacio').cuerpo as object)

    expect(texto()).toContain('No emitimos ningún extracto con ese código')
    expect(fixture.nativeElement.querySelector('input[type=file]')).toBeNull()
  })

  it('dice que el código no vence', async () => {
    abrir()
    await escribir(CODIGO)
    await responder({ autentico: true, emitidoEn: '2026-12-01T13:30:00Z', desde: '2026-11-01', hasta: '2026-11-30', huellaDelArchivo: 'a' })

    expect(fixture.nativeElement.textContent).toContain('El código no vence')
    http.verify()
  })

  it('distingue el archivo original del modificado sin mandarlo a ningún lado', async () => {
    abrir()
    await escribir(CODIGO)
    await responder({ autentico: true, emitidoEn: '2026-12-01T13:30:00Z', desde: '2026-11-01', hasta: '2026-11-30', huellaDelArchivo: await huellaDe(new Blob(['saldo 100'])) })

    await elegir('saldo 100', 'El archivo es el original')
    await elegir('saldo 900', 'Este archivo no es el que emitimos')
    http.verify()
  })

  it('suelta el archivo apenas lo tomó: no queda elegido en la página', async () => {
    abrir()
    await escribir(CODIGO)
    await responder({ autentico: true, emitidoEn: '2026-09-09T14:30:00Z', desde: '2026-08-01', hasta: '2026-08-31', huellaDelArchivo: 'x' })
    const entrada = fixture.nativeElement.querySelector('input[type=file]') as HTMLInputElement
    const escrito: string[] = []
    Object.defineProperty(entrada, 'value', { configurable: true, set: (v: string) => escrito.push(v), get: () => '' })
    await elegir('%PDF-otro', 'no es el que emitimos')
    expect(escrito).toEqual([''])
  })

  it('el código del QR se consulta solo y sale de la dirección', async () => {
    await llegarCon(CODIGO)
    abrir()
    await expect.poll(() => window.location.hash).toBe('')
    TestBed.tick()

    const pedido = http.expectOne(URL_DE_COMPROBACION)
    expect(pedido.request.method).toBe('POST')
    expect(pedido.request.body).toEqual({ codigo: CODIGO })
  })

  it('un código incompleto se corrige en el campo, sin consultar; un QR roto no rompe la página', async () => {
    await llegarCon('%E0%A4%A')
    abrir()
    await escribir('AP15T')

    expect(texto()).toContain('El código tiene 20 letras y números')
    expect((fixture.nativeElement.querySelector('input') as HTMLInputElement).value).toBe('AP15T')
    http.expectNone(URL_DE_COMPROBACION)
  })

  it('si el servicio falla lo dice y deja reintentar, sin decir que el extracto es falso', async () => {
    abrir()
    await escribir(CODIGO)
    http.expectOne(URL_DE_COMPROBACION).flush({ codigo: 'AP-GW-503' }, { status: 503, statusText: 'x' })
    await fixture.whenStable()

    expect(fixture.nativeElement.querySelector('ap-estado-de-error')).not.toBeNull()
    expect(texto()).not.toContain('No emitimos')
  })
})
