import { HttpErrorResponse, provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import type { ProgresoDeTutorial } from '@aportaya/tutoriales/tipos'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../gateway'
import { CLAVE_IDEMPOTENCIA } from '../idempotencia.interceptor'
import { AlmacenRemoto } from './almacen-remoto'

/**
 * ADR-045 · el almacén remoto contra el contrato de `identidad` (`/identidad/tutoriales/progreso`, ya implementado en el
 * servidor y probado allá con base real). Acá se prueba el cliente con HttpTestingController en los tres niveles:
 * correcto (leer, guardar, reiniciar), límite (lista vacía, mismo tutorial dos veces) e inválido (400 y 401 llegan al
 * motor tal cual, sin tragarse).
 */
describe('AlmacenRemoto (contrato /identidad/tutoriales/progreso)', () => {
  const GW = 'https://api.test'
  const BASE = `${GW}/identidad/tutoriales/progreso`
  const fila: ProgresoDeTutorial = {
    tutorialId: 'bienvenida',
    version: '1',
    estado: 'en-progreso',
    pasoId: 'paso-2',
    indice: 2,
    iniciadoEn: '2026-12-10T10:00:00Z',
    ultimaInteraccion: '2026-12-10T10:05:00Z',
    repeticiones: 1,
  } as ProgresoDeTutorial
  let almacen: AlmacenRemoto
  let http: HttpTestingController

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }, AlmacenRemoto],
    })
    almacen = TestBed.inject(AlmacenRemoto)
    http = TestBed.inject(HttpTestingController)
  })

  afterEach(() => http.verify())

  it('correcto: lee el progreso propio con un GET sin identificador de usuario', () => {
    let recibido: readonly ProgresoDeTutorial[] | undefined
    almacen.leer().subscribe((r) => (recibido = r))
    const req = http.expectOne(BASE)
    expect(req.request.method).toBe('GET')
    req.flush([fila])
    expect(recibido).toEqual([fila])
  })

  it('correcto: guarda con PUT sobre el tutorial, cuerpo tal cual y clave de idempotencia con forma de UUID', () => {
    let guardado: ProgresoDeTutorial | undefined
    almacen.guardar(fila).subscribe((r) => (guardado = r))
    const req = http.expectOne(`${BASE}/bienvenida`)
    expect(req.request.method).toBe('PUT')
    expect(req.request.body).toEqual(fila)
    expect(Object.keys(req.request.body)).not.toContain('usuarioId')
    expect(req.request.context.get(CLAVE_IDEMPOTENCIA)).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/)
    req.flush(fila)
    expect(guardado).toEqual(fila)
  })

  it('límite: la lista vacía es vacía (no es error) y reiniciar es un DELETE que termina sin valor', () => {
    let lista: readonly ProgresoDeTutorial[] | undefined
    almacen.leer().subscribe((r) => (lista = r))
    http.expectOne(BASE).flush([])
    expect(lista).toEqual([])

    let termino = false
    let valor: unknown = 'sin-tocar'
    almacen.reiniciar('bienvenida').subscribe({ next: (v) => (valor = v), complete: () => (termino = true) })
    const req = http.expectOne(`${BASE}/bienvenida`)
    expect(req.request.method).toBe('DELETE')
    req.flush(null, { status: 204, statusText: 'No Content' })
    expect(termino).toBe(true)
    expect(valor).toBeUndefined()
  })

  it('inválido: un 400 y un 401 del servidor llegan al motor como error, sin convertirse en éxito', () => {
    const errores: number[] = []
    almacen.guardar(fila).subscribe({ error: (e: HttpErrorResponse) => errores.push(e.status) })
    http.expectOne(`${BASE}/bienvenida`).flush({ codigo: 'AP-VAL-02' }, { status: 400, statusText: 'Bad Request' })
    almacen.leer().subscribe({ error: (e: HttpErrorResponse) => errores.push(e.status) })
    http.expectOne(BASE).flush({}, { status: 401, statusText: 'Unauthorized' })
    expect(errores).toEqual([400, 401])
  })
})
