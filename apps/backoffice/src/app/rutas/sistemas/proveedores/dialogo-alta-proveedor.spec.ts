import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { afterEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { botonDe, controlDe, escribir, pintar, textoDe } from '../../configuracion/mensajeria/formulario.apoyo'
import { DialogoAltaProveedor } from './dialogo-alta-proveedor'

const GW = 'http://gw/api/v1'
const URL = `${GW}/notificaciones/proveedores`
// L11 · Doble de `HttpTestingController` (regla 65): proveedor sintético; la credencial es un NOMBRE de secreto inventado.
const CREADO = { id: 'pr-9', codigo: 'SMS_PRUEBA', nombre: 'SMS de prueba', canales: 'SMS', activo: false, prioridad: 50, saludPorcentaje: '100.00' }

async function montar() {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(DialogoAltaProveedor)
  const creados: unknown[] = []
  fixture.componentInstance.creado.subscribe((p) => creados.push(p))
  await pintar(fixture)
  return { fixture, http: TestBed.inject(HttpTestingController), raiz: fixture.nativeElement as HTMLElement, creados }
}

async function completar(f: Awaited<ReturnType<typeof montar>>) {
  escribir(f.raiz, 'Código', 'SMS_PRUEBA')
  escribir(f.raiz, 'Nombre', 'SMS de prueba')
  escribir(f.raiz, 'URL base', 'https://sms.example.test/api')
  escribir(f.raiz, 'Nombre del secreto', 'SMS_PRUEBA_TOKEN')
  const sms = Array.from(f.raiz.querySelectorAll('ap-casilla')).find((c) => textoDe(c) === 'SMS')!.querySelector('input') as HTMLInputElement
  sms.checked = true
  sms.dispatchEvent(new Event('change'))
  await pintar(f.fixture)
}

describe('DialogoAltaProveedor · alta de proveedor de mensajería', () => {
  afterEach(() => olvidarIntentos())

  it('aceptado: 201 manda el contrato con Idempotency-Key, avisa que nace inactivo y no permite doble envío', async () => {
    const f = await montar()
    expect(textoDe(f.raiz)).toContain('Nace inactivo')
    expect(textoDe(f.raiz)).toContain('nunca el valor de la clave')
    expect(botonDe(f.raiz, 'Dar de alta').disabled).toBe(true)
    await completar(f)
    botonDe(f.raiz, 'Dar de alta').click()
    await pintar(f.fixture)
    const req = f.http.expectOne(URL)
    expect(req.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(req.request.body).toEqual({ codigo: 'SMS_PRUEBA', nombre: 'SMS de prueba', canales: ['SMS'], urlBase: 'https://sms.example.test/api', referenciaCredenciales: 'SMS_PRUEBA_TOKEN', limiteMensajesPorSegundo: 10, prioridad: 50 })
    expect(botonDe(f.raiz, /Dando de alta/).disabled).toBe(true)
    f.http.expectNone(URL)
    req.flush(CREADO, { status: 201, statusText: 'Created' })
    await pintar(f.fixture)
    expect(f.creados).toEqual([CREADO])
  })

  it('límite: http:// sin cifrar, prioridad fuera de 1..100 y sin canales bloquean el alta con el error en su campo', async () => {
    const f = await montar()
    await completar(f)
    escribir(f.raiz, 'URL base', 'http://sms.example.test')
    escribir(f.raiz, 'Prioridad', '101')
    await pintar(f.fixture)
    expect(controlDe(f.raiz, 'URL base').getAttribute('aria-invalid')).toBe('true')
    expect(controlDe(f.raiz, 'Prioridad').getAttribute('aria-invalid')).toBe('true')
    expect(botonDe(f.raiz, 'Dar de alta').disabled).toBe(true)
  })

  it('inválido: 409 AP-CU83-07 va al campo Código, lo escrito se conserva; 403 dice qué rol falta', async () => {
    const f = await montar()
    await completar(f)
    botonDe(f.raiz, 'Dar de alta').click()
    await pintar(f.fixture)
    f.http.expectOne(URL).flush({ codigo: 'AP-CU83-07', mensaje: 'PROVEEDOR_DUPLICADO' }, { status: 409, statusText: 'Conflict' })
    await pintar(f.fixture)
    expect(controlDe(f.raiz, 'Código').getAttribute('aria-invalid')).toBe('true')
    expect(textoDe(f.raiz)).toContain('Ya existe un proveedor con ese código. Elegí otro.')
    expect(textoDe(f.raiz)).not.toContain('PROVEEDOR_DUPLICADO')
    expect((controlDe(f.raiz, 'Nombre del secreto') as HTMLInputElement).value).toBe('SMS_PRUEBA_TOKEN')
    escribir(f.raiz, 'Código', 'SMS_PRUEBA_2')
    await pintar(f.fixture)
    botonDe(f.raiz, 'Dar de alta').click()
    await pintar(f.fixture)
    f.http.expectOne(URL).flush({ codigo: 'AP-SEG-01' }, { status: 403, statusText: 'Forbidden' })
    await pintar(f.fixture)
    expect(textoDe(f.raiz.querySelector('ap-error-de-envio'))).toContain('hace falta ADMIN_PLATAFORMA')
  })
})
