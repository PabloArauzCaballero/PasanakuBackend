import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { afterEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import type { PlantillaEnLista } from '../dominio/cu80-cu83-mensajeria'
import { DialogoNuevaVersion } from './dialogo-nueva-version'
import { botonDe, controlDe, escribir, pintar, textoDe } from './formulario.apoyo'

const GW = 'http://gw/api/v1'
// L11 · Doble de `HttpTestingController` (regla 65): plantilla sintética.
const FILA = { plantillaId: 'p-1', codigo: 'AVISO_DE_CUOTA', evento: 'CUOTA_POR_VENCER', canal: 'CORREO', categoriaProveedor: 'UTILITY', estadoAprobacion: 'APROBADA', activa: true, versionId: 'v-2', version: 2, idioma: 'es', vigenteDesde: '2026-12-01T04:00:00Z' } as unknown as PlantillaEnLista
const DETALLE = { plantillaId: 'p-1', codigo: 'AVISO_DE_CUOTA', canal: 'CORREO', versionId: 'v-2', version: 2, idioma: 'es', asunto: 'Tu cuota', cuerpo: 'Vence el {{fecha}}.', variables: [{ nombre: 'fecha', tipo: 'date' }], estadoRevision: 'APROBADA', propuestaPorMi: false }
const POST = `${GW}/notificaciones/plantillas/p-1/versiones`

async function montar() {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(DialogoNuevaVersion)
  fixture.componentRef.setInput('fila', FILA)
  const propuestas: unknown[] = []
  fixture.componentInstance.propuesta.subscribe((p) => propuestas.push(p))
  fixture.detectChanges()
  await new Promise<void>((r) => setTimeout(r, 0))
  return { fixture, http: TestBed.inject(HttpTestingController), raiz: fixture.nativeElement as HTMLElement, propuestas }
}

describe('DialogoNuevaVersion · editar es proponer una versión nueva', () => {
  afterEach(() => olvidarIntentos())

  it('aceptado: arranca con el texto vigente, conserva el tipo de cada variable y propone con clave', async () => {
    const f = await montar()
    f.http.expectOne(`${GW}/notificaciones/plantillas/versiones/v-2`).flush(DETALLE)
    await pintar(f.fixture)
    expect((controlDe(f.raiz, 'Cuerpo del mensaje') as HTMLTextAreaElement).value).toBe('Vence el {{fecha}}.')
    escribir(f.raiz, 'Cuerpo del mensaje', 'Vence el {{fecha}} por {{monto}}.')
    await pintar(f.fixture)
    escribir(f.raiz, 'Tipo de monto', 'money')
    await pintar(f.fixture)
    botonDe(f.raiz, 'Proponer versión').click()
    await pintar(f.fixture)
    const req = f.http.expectOne(POST)
    expect(req.request.headers.has('Idempotency-Key')).toBe(true)
    expect(req.request.body).toEqual({ idioma: 'es', asunto: 'Tu cuota', cuerpo: 'Vence el {{fecha}} por {{monto}}.', variables: [{ nombre: 'fecha', tipo: 'date' }, { nombre: 'monto', tipo: 'money' }] })
    req.flush({ plantillaId: 'p-1', versionId: 'v-3', version: 3, estadoRevision: 'PENDIENTE' }, { status: 201, statusText: 'Created' })
    await pintar(f.fixture)
    expect(f.propuestas).toEqual([{ plantillaId: 'p-1', versionId: 'v-3', version: 3, estadoRevision: 'PENDIENTE', codigo: 'AVISO_DE_CUOTA' }])
  })

  it('límite: un idioma mal escrito marca el campo y bloquea proponer', async () => {
    const f = await montar()
    f.http.expectOne(`${GW}/notificaciones/plantillas/versiones/v-2`).flush(DETALLE)
    await pintar(f.fixture)
    escribir(f.raiz, 'Idioma', 'ES_bo')
    await pintar(f.fixture)
    expect(controlDe(f.raiz, 'Idioma').getAttribute('aria-invalid')).toBe('true')
    expect(botonDe(f.raiz, 'Proponer versión').disabled).toBe(true)
  })

  it('inválido: si no se puede leer la versión base, error accionable y proponer bloqueado; 404 al proponer se explica', async () => {
    const f = await montar()
    f.http.expectOne(`${GW}/notificaciones/plantillas/versiones/v-2`).flush({ codigo: 'X' }, { status: 500, statusText: 'Error' })
    await pintar(f.fixture)
    expect(f.raiz.querySelector('[role="alert"]')).not.toBeNull()
    expect(botonDe(f.raiz, 'Proponer versión').disabled).toBe(true)
    botonDe(f.raiz, 'Volver a intentar').click()
    f.fixture.detectChanges()
    await new Promise<void>((r) => setTimeout(r, 0))
    f.http.expectOne(`${GW}/notificaciones/plantillas/versiones/v-2`).flush(DETALLE)
    await pintar(f.fixture)
    botonDe(f.raiz, 'Proponer versión').click()
    await pintar(f.fixture)
    f.http.expectOne(POST).flush({ codigo: 'AP-CU80-13', mensaje: 'x' }, { status: 404, statusText: 'Not Found' })
    await pintar(f.fixture)
    expect(textoDe(f.raiz.querySelector('ap-error-de-envio'))).toContain('Esa plantilla o versión ya no existe. Recargá la lista.')
  })
})
