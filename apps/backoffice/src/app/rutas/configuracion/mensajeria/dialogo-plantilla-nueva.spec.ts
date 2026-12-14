import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { afterEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { DialogoPlantillaNueva } from './dialogo-plantilla-nueva'
import { botonDe, controlDe, escribir, pintar, textoDe } from './formulario.apoyo'

const GW = 'http://gw/api/v1'
const URL = `${GW}/notificaciones/plantillas`

// L11 · Doble de `HttpTestingController` (regla 65): datos sintéticos, ningún mensaje real. Con los interceptores reales
// de idempotencia y de errores, para ver la cabecera y el error ya traducido como en la app.
async function montar() {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(DialogoPlantillaNueva)
  const propuestas: unknown[] = []
  fixture.componentInstance.propuesta.subscribe((p) => propuestas.push(p))
  await pintar(fixture)
  return { fixture, http: TestBed.inject(HttpTestingController), raiz: fixture.nativeElement as HTMLElement, propuestas }
}

async function completar(f: Awaited<ReturnType<typeof montar>>) {
  escribir(f.raiz, 'Código', 'AVISO_DE_CUOTA')
  escribir(f.raiz, 'Evento que la usa', 'CUOTA_POR_VENCER')
  escribir(f.raiz, 'Descripción', 'Aviso previo al vencimiento de la cuota')
  escribir(f.raiz, 'Cuerpo del mensaje', 'Hola {{nombre}}, tu cuota vence el {{ fecha }}.')
  await pintar(f.fixture)
  escribir(f.raiz, 'Tipo de fecha', 'date')
  await pintar(f.fixture)
}

describe('DialogoPlantillaNueva · proponer con cuatro ojos', () => {
  afterEach(() => olvidarIntentos())

  it('aceptado: 201 manda el contrato con variables derivadas del texto e Idempotency-Key; en vuelo no hay doble envío', async () => {
    const f = await montar()
    expect(botonDe(f.raiz, 'Proponer plantilla').disabled).toBe(true) // vacío: no se puede enviar
    await completar(f)
    botonDe(f.raiz, 'Proponer plantilla').click()
    await pintar(f.fixture)
    const req = f.http.expectOne(URL)
    expect(req.request.method).toBe('POST')
    expect(req.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(req.request.body).toEqual({
      codigo: 'AVISO_DE_CUOTA', evento: 'CUOTA_POR_VENCER', canal: 'CORREO', descripcion: 'Aviso previo al vencimiento de la cuota', categoriaProveedor: 'UTILITY',
      version: { idioma: 'es-BO', cuerpo: 'Hola {{nombre}}, tu cuota vence el {{ fecha }}.', variables: [{ nombre: 'nombre', tipo: 'string' }, { nombre: 'fecha', tipo: 'date' }] },
    })
    const enVuelo = botonDe(f.raiz, /Proponiendo/)
    expect(enVuelo.disabled).toBe(true)
    enVuelo.click()
    f.http.expectNone(URL) // el segundo clic no sale
    req.flush({ plantillaId: 'p-9', versionId: 'v-9', version: 1, estadoRevision: 'PENDIENTE' }, { status: 201, statusText: 'Created' })
    await pintar(f.fixture)
    expect(f.propuestas).toEqual([{ plantillaId: 'p-9', versionId: 'v-9', version: 1, estadoRevision: 'PENDIENTE', codigo: 'AVISO_DE_CUOTA' }])
  })

  it('límite: un código con minúsculas marca el campo y bloquea enviar; sin marcas, avisa que el texto es fijo', async () => {
    const f = await montar()
    escribir(f.raiz, 'Código', 'aviso')
    await pintar(f.fixture)
    expect(controlDe(f.raiz, 'Código').getAttribute('aria-invalid')).toBe('true')
    expect(textoDe(f.raiz)).toContain('Usá mayúsculas, números y _')
    expect(textoDe(f.raiz)).toContain('Sin variables: el texto es fijo.')
    expect(botonDe(f.raiz, 'Proponer plantilla').disabled).toBe(true)
  })

  it('inválido: 409 AP-CU80-08 va al campo Código (con aria), lo escrito se conserva y cambiar el código lo limpia', async () => {
    const f = await montar()
    await completar(f)
    botonDe(f.raiz, 'Proponer plantilla').click()
    await pintar(f.fixture)
    f.http.expectOne(URL).flush({ codigo: 'AP-CU80-08', mensaje: 'duplicate key value violates unique constraint', trazaId: 't-1' }, { status: 409, statusText: 'Conflict' })
    await pintar(f.fixture)
    const codigo = controlDe(f.raiz, 'Código')
    expect(codigo.getAttribute('aria-invalid')).toBe('true')
    expect(textoDe(f.raiz.querySelector(`#${codigo.getAttribute('aria-describedby')}`))).toBe('Ya existe una plantilla con ese código. Elegí otro.')
    expect(textoDe(f.raiz)).not.toContain('duplicate key')
    expect((controlDe(f.raiz, 'Cuerpo del mensaje') as HTMLTextAreaElement).value).toContain('{{nombre}}')
    expect(botonDe(f.raiz, 'Proponer plantilla').disabled).toBe(true) // mismo código: reenviar daría lo mismo
    escribir(f.raiz, 'Código', 'AVISO_DE_CUOTA_2')
    await pintar(f.fixture)
    expect(codigo.getAttribute('aria-invalid')).toBeNull()
    expect(botonDe(f.raiz, 'Proponer plantilla').disabled).toBe(false)
  })

  it('inválido: 422 AP-CU80-09 va a Evento y AP-CU80-12 a las variables; 403 dice qué rol falta', async () => {
    const f = await montar()
    await completar(f)
    botonDe(f.raiz, 'Proponer plantilla').click()
    await pintar(f.fixture)
    f.http.expectOne(URL).flush({ codigo: 'AP-CU80-09', mensaje: 'x' }, { status: 422, statusText: 'Unprocessable' })
    await pintar(f.fixture)
    expect(controlDe(f.raiz, 'Evento que la usa').getAttribute('aria-invalid')).toBe('true')
    escribir(f.raiz, 'Evento que la usa', 'CUOTA_VENCIDA')
    await pintar(f.fixture)
    botonDe(f.raiz, 'Proponer plantilla').click()
    await pintar(f.fixture)
    f.http.expectOne(URL).flush({ codigo: 'AP-CU80-12', mensaje: 'x' }, { status: 422, statusText: 'Unprocessable' })
    await pintar(f.fixture)
    expect(textoDe(f.raiz.querySelector('fieldset [role="alert"]'))).toContain('Las variables no coinciden')
    escribir(f.raiz, 'Cuerpo del mensaje', 'Hola {{nombre}}.')
    await pintar(f.fixture)
    botonDe(f.raiz, 'Proponer plantilla').click()
    await pintar(f.fixture)
    f.http.expectOne(URL).flush({ codigo: 'AP-SEG-01', mensaje: 'Forbidden' }, { status: 403, statusText: 'Forbidden' })
    await pintar(f.fixture)
    expect(textoDe(f.raiz.querySelector('ap-error-de-envio'))).toContain('hace falta ADMIN_PLATAFORMA')
  })
})
