import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { afterEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import type { PlantillaEnLista } from '../dominio/cu80-cu83-mensajeria'
import { DialogoRevisarVersion } from './dialogo-revisar-version'
import { botonDe, escribir, pintar, textoDe } from './formulario.apoyo'

const GW = 'http://gw/api/v1'
const BASE = `${GW}/notificaciones/plantillas/versiones/v-7`
// L11 · Doble de `HttpTestingController` (regla 65): una versión sintética, ningún texto real.
const FILA = { plantillaId: 'p-1', codigo: 'AVISO_DE_CUOTA', evento: 'CUOTA_POR_VENCER', canal: 'SMS', categoriaProveedor: 'UTILITY', estadoAprobacion: 'APROBADA', activa: false, versionId: 'v-7', version: 3, idioma: 'es-BO', vigenteDesde: '2026-12-01T04:00:00Z', estadoRevision: 'PENDIENTE' } as unknown as PlantillaEnLista
const DETALLE = { plantillaId: 'p-1', codigo: 'AVISO_DE_CUOTA', canal: 'SMS', versionId: 'v-7', version: 3, idioma: 'es-BO', cuerpo: 'Hola {{nombre}}, tu cuota vence el {{fecha}}.', variables: [{ nombre: 'nombre', tipo: 'string' }, { nombre: 'fecha', tipo: 'date' }], estadoRevision: 'PENDIENTE', propuestaPorMi: false }

async function montar(detalle: object = DETALLE) {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(DialogoRevisarVersion)
  fixture.componentRef.setInput('fila', FILA)
  const revisadas: unknown[] = []
  fixture.componentInstance.revisada.subscribe((r) => revisadas.push(r))
  fixture.detectChanges()
  await new Promise<void>((r) => setTimeout(r, 0))
  const http = TestBed.inject(HttpTestingController)
  http.expectOne(BASE).flush(detalle)
  await pintar(fixture)
  return { fixture, http, raiz: fixture.nativeElement as HTMLElement, revisadas }
}

describe('DialogoRevisarVersion · cuatro ojos', () => {
  afterEach(() => olvidarIntentos())

  it('aceptado: muestra el texto y las variables; Aprobar hace POST /aprobacion sin cuerpo, con clave, y avisa', async () => {
    const f = await montar()
    expect(textoDe(f.raiz)).toContain('Hola {{nombre}}, tu cuota vence el {{fecha}}.')
    expect(textoDe(f.raiz)).toContain('fecha · Fecha')
    expect(textoDe(f.raiz)).toContain('Pendiente de revisión')
    botonDe(f.raiz, 'Aprobar versión').click()
    await pintar(f.fixture)
    const req = f.http.expectOne(`${BASE}/aprobacion`)
    expect(req.request.body).toBeNull()
    expect(req.request.headers.has('Idempotency-Key')).toBe(true)
    expect(botonDe(f.raiz, /Aprobando/).disabled).toBe(true)
    req.flush({ ...DETALLE, estadoRevision: 'APROBADA' })
    await pintar(f.fixture)
    expect(f.revisadas).toEqual([{ codigo: 'AVISO_DE_CUOTA', version: 3, aprobada: true }])
  })

  it('aceptado: Rechazar exige motivo (3..300) y lo manda en el cuerpo', async () => {
    const f = await montar()
    const rechazar = () => botonDe(f.raiz, 'Rechazar versión')
    expect(rechazar().disabled).toBe(true)
    escribir(f.raiz, 'Motivo del rechazo', 'no')
    await pintar(f.fixture)
    expect(rechazar().disabled).toBe(true)
    expect(textoDe(f.raiz)).toContain('entre 3 y 300 caracteres')
    escribir(f.raiz, 'Motivo del rechazo', 'El monto no lleva moneda')
    await pintar(f.fixture)
    rechazar().click()
    await pintar(f.fixture)
    const req = f.http.expectOne(`${BASE}/rechazo`)
    expect(req.request.body).toEqual({ motivo: 'El monto no lleva moneda' })
    req.flush({ ...DETALLE, estadoRevision: 'RECHAZADA', motivoRechazo: 'El monto no lleva moneda' })
    await pintar(f.fixture)
    expect(f.revisadas).toEqual([{ codigo: 'AVISO_DE_CUOTA', version: 3, aprobada: false }])
  })

  it('límite: si la propuso quien mira, aprobar y rechazar quedan deshabilitados con la explicación', async () => {
    const f = await montar({ ...DETALLE, propuestaPorMi: true })
    expect(botonDe(f.raiz, 'Aprobar versión').disabled).toBe(true)
    expect(f.raiz.querySelector('ap-area-de-texto')).toBeNull()
    expect(textoDe(f.raiz)).toContain('No podés aprobar una versión que propusiste vos: tiene que revisarla otro operador.')
  })

  it('límite: una versión ya revisada no ofrece decidir', async () => {
    const f = await montar({ ...DETALLE, estadoRevision: 'APROBADA' })
    expect(botonDe(f.raiz, 'Aprobar versión').disabled).toBe(true)
    expect(textoDe(f.raiz)).toContain('Esta versión ya fue revisada (Aprobada)')
  })

  it('inválido: 409 AP-CU80-10 (mismo proponente) y AP-CU80-11 (ya revisada) se leen en lenguaje propio, sin el crudo', async () => {
    const f = await montar()
    botonDe(f.raiz, 'Aprobar versión').click()
    await pintar(f.fixture)
    f.http.expectOne(`${BASE}/aprobacion`).flush({ codigo: 'AP-CU80-10', mensaje: 'MISMO_PROPONENTE', trazaId: 't-9' }, { status: 409, statusText: 'Conflict' })
    await pintar(f.fixture)
    const error = textoDe(f.raiz.querySelector('ap-error-de-envio'))
    expect(error).toContain('No podés aprobar una versión que propusiste vos: tiene que revisarla otro operador.')
    expect(error).toContain('t-9')
    expect(error).not.toContain('MISMO_PROPONENTE')
    botonDe(f.raiz, 'Aprobar versión').click()
    await pintar(f.fixture)
    f.http.expectOne(`${BASE}/aprobacion`).flush({ codigo: 'AP-CU80-11', mensaje: 'VERSION_NO_PENDIENTE' }, { status: 409, statusText: 'Conflict' })
    await pintar(f.fixture)
    expect(textoDe(f.raiz.querySelector('ap-error-de-envio'))).toContain('Ya la revisó otra persona; recargá la lista para ver cómo quedó.')
  })
})
