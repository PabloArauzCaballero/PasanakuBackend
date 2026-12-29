import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../../nucleo/gateway'
import { Sesion } from '../../../../nucleo/sesion'
import { PropuestasPendientes } from './propuestas-pendientes'

const URL = 'http://gw/api/v1/tarifas/tarifarios/propuestas'
// Sintético con la forma del contrato (doble de `HttpTestingController`, regla 65).
const PROPUESTA = {
  id: 'p-1', codigo: 'TAR-EJEMPLO', nombre: 'Tarifario 2027', tipoCambio: 'REDUCCION', diasPreaviso: 0, actaComite: 'ACTA-1',
  deltaIngresoEstimado: '-10.00', moneda: 'BOB', usuariosImpactados: 3, estado: 'PROPUESTA', propuestaPor: 'op-finanzas', propuestaEn: '2026-12-28T12:00:00Z',
}

async function pintar(fixture: { whenStable: () => Promise<unknown>; detectChanges: () => void }) {
  await new Promise<void>((r) => queueMicrotask(r))
  await Promise.resolve()
  await fixture.whenStable()
  fixture.detectChanges()
}

async function montar(permisos: string[], yo: string) {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'http://gw/api/v1' }],
  })
  TestBed.inject(Sesion).abrir('t', permisos, 'oficial', yo)
  const fixture = TestBed.createComponent(PropuestasPendientes)
  fixture.detectChanges()
  const http = TestBed.inject(HttpTestingController)
  const req = http.expectOne((r) => r.url === URL)
  expect(req.request.params.get('estado')).toBe('PROPUESTA')
  req.flush({ items: [PROPUESTA] })
  await pintar(fixture)
  return { fixture, http, raiz: fixture.nativeElement as HTMLElement }
}

const boton = (raiz: HTMLElement, texto: string) => Array.from(raiz.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)
const componente = (f: { componentInstance: unknown }) =>
  f.componentInstance as { publicar(p: typeof PROPUESTA): void; devolver(p: typeof PROPUESTA): void; motivo: { set(v: string): void }; errorDeMotivo(): string }

describe('PropuestasPendientes (CU-34, contra HTTP simulado)', () => {
  it('correcto: quien decide ve Publicar y Devolver, y publicar llama al contrato y recarga', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'], 'op-contabilidad')
    expect(boton(raiz, 'Publicar')).toBeDefined()
    expect(boton(raiz, 'Devolver')).toBeDefined()
    componente(fixture).publicar(PROPUESTA)
    const req = http.expectOne(`${URL}/p-1/publicacion`)
    expect(req.request.method).toBe('POST')
    req.flush({})
    http.expectOne((r) => r.url === URL).flush({ items: [] })
    await pintar(fixture)
    expect(raiz.textContent).toContain('quedó publicada en preaviso')
    http.verify()
  })

  it('límite: quien la propuso no ve las acciones, y quien solo consulta tampoco', async () => {
    const mia = await montar(['TARIFARIO_PUBLICAR'], 'op-finanzas')
    expect(boton(mia.raiz, 'Publicar')).toBeUndefined()
    expect(mia.raiz.textContent).toContain('La propusiste vos')
    TestBed.resetTestingModule()
    const consulta = await montar(['TARIFARIO_CONSULTAR'], 'op-comercial')
    expect(boton(consulta.raiz, 'Publicar')).toBeUndefined()
  })

  it('inválido: devolver sin motivo no llama al servidor; con motivo, el AP-CU34-10 se explica', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'], 'op-contabilidad')
    componente(fixture).devolver(PROPUESTA)
    http.expectNone((r) => r.method === 'POST')
    expect(componente(fixture).errorDeMotivo()).not.toBe('')
    componente(fixture).motivo.set('Falta el respaldo')
    componente(fixture).devolver(PROPUESTA)
    const req = http.expectOne(`${URL}/p-1/devolucion`)
    expect(req.request.body).toEqual({ motivo: 'Falta el respaldo' })
    req.flush({ codigo: 'AP-CU34-10', mensaje: 'crudo del backend', trazaId: 't' }, { status: 422, statusText: 'x' })
    http.expectOne((r) => r.url === URL).flush({ items: [] })
    await pintar(fixture)
    expect(raiz.textContent).toContain('ya fue resuelta')
    expect(raiz.textContent).not.toContain('crudo del backend')
  })
})
