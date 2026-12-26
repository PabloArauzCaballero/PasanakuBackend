import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY, GW } from '../../../nucleo/gateway'
import { PantallaErrores } from './pantalla-errores'

/** Las respuestas de `auditoria` son un doble declarado (regla 65), con la forma del contrato. Datos sintéticos. */
const error = (i: number, estado = 'NUEVO') => ({ id: `e-${i}`, superficie: 'APP_WEB', tipo: 'TypeError', pantalla: `/pantalla-${i}`, estado, veces: 1200, sesiones: 40, ultimaVersion: '1.4.0', primeraVezEn: '2026-12-20T10:00:00Z', ultimaVezEn: '2026-12-25T10:00:00Z' })
const ficha = (estado: string) => ({ error: error(1, estado), pasos: ['abrir (main.js:1:2)'], versiones: [{ version: '1.4.0', veces: 1200, sesiones: 40, ultimaVezEn: '2026-12-25T10:00:00Z' }], trazas: ['0123456789abcdef0123456789abcdef'] })

describe('PantallaErrores · CU-190', () => {
  let vista: ComponentFixture<PantallaErrores>
  let http: HttpTestingController
  const texto = () => (vista.nativeElement as HTMLElement).textContent ?? ''
  const boton = (nombre: RegExp) => [...(vista.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => nombre.test(b.textContent ?? ''))
  const listar = async (cuerpo: object) => {
    http.expectOne((r) => r.method === 'GET' && r.url.startsWith(`${GW}/plataforma/errores-de-cliente?`)).flush(cuerpo)
    await vista.whenStable()
  }
  const abrir = async (estado = 'NUEVO') => {
    await listar({ items: [error(1, estado)], total: 1 })
    boton(/^\s*Ver/)!.click()
    await new Promise((r) => setTimeout(r))
    http.expectOne(`${GW}/plataforma/errores-de-cliente/e-1`).flush(ficha(estado))
    await vista.whenStable()
  }
  const escribirNota = async (nota: string) => {
    const area = (vista.nativeElement as HTMLElement).querySelector('textarea')!
    area.value = nota
    area.dispatchEvent(new Event('input'))
    await vista.whenStable()
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
    vista = TestBed.createComponent(PantallaErrores)
    vista.detectChanges()
    await new Promise((r) => setTimeout(r))
  })
  afterEach(() => vista.destroy())

  it('con datos: dice cuántas veces, a cuántas sesiones, desde qué versión y su estado', async () => {
    await listar({ items: [error(1, 'REAPARECIO')], total: 1 })
    for (const t of ['TypeError', '/pantalla-1', 'App web', '1.200', '40', '1.4.0', 'Reapareció']) expect(texto()).toContain(t)
    expect((await axe(vista.nativeElement)).violations).toEqual([])
  })

  it('si se descartaron envíos lo dice, y si no, no', async () => {
    await listar({ items: [error(1)], total: 1, descartadosUltimaHora: 1200 })
    expect(texto()).toContain('se descartaron 1.200 envíos por exceso')
    vista.destroy()
    vista = TestBed.createComponent(PantallaErrores)
    vista.detectChanges()
    await new Promise((r) => setTimeout(r))
    await listar({ items: [error(1)], total: 1, descartadosUltimaHora: 0 })
    expect(texto()).not.toContain('por exceso')
  })

  it('vacío: orienta', async () => {
    await listar({ items: [], total: 0 })
    expect(texto()).toContain('No hay errores registrados.')
  })

  it('error: lo dice sin el texto del servidor y deja reintentar', async () => {
    http.expectOne((r) => r.url.includes('errores-de-cliente')).flush({ mensaje: 'select * from x', trazaId: 'abc' }, { status: 500, statusText: 'x' })
    await vista.whenStable()
    expect(texto()).not.toContain('select')
    expect(boton(/intentar/i)).toBeTruthy()
  })

  it('si hay más de los que trae, lo dice', async () => {
    await listar({ items: [error(1)], total: 340 })
    expect(texto()).toContain('más recientes de 340')
  })

  it('tomarlo exige una nota y manda el estado que se vio', async () => {
    await abrir()
    expect(boton(/Tomar/)!.disabled).toBe(true)
    await escribirNota('lo estoy mirando')
    boton(/Tomar/)!.click()
    boton(/Tomar/)!.click()
    const pedido = http.expectOne(`${GW}/plataforma/errores-de-cliente/e-1/estado`)
    expect(pedido.request.body).toEqual({ desde: 'NUEVO', hacia: 'EN_CURSO', nota: 'lo estoy mirando' })
    pedido.flush(ficha('EN_CURSO'))
    await new Promise((r) => setTimeout(r))
    vista.detectChanges()
    expect(boton(/Tomar/)).toBeUndefined()
    expect(boton(/Marcar resuelto/)).toBeTruthy()
  })

  it('si otra persona lo movió, lo dice, lo vuelve a leer y conserva la nota', async () => {
    await abrir()
    await escribirNota('lo estoy mirando')
    boton(/Tomar/)!.click()
    http.expectOne(`${GW}/plataforma/errores-de-cliente/e-1/estado`).flush({ codigo: 'AP-CU190-02' }, { status: 409, statusText: 'x' })
    await new Promise((r) => setTimeout(r))
    vista.detectChanges()
    await new Promise((r) => setTimeout(r))
    http.expectOne(`${GW}/plataforma/errores-de-cliente/e-1`).flush(ficha('EN_CURSO'))
    await new Promise((r) => setTimeout(r))
    vista.detectChanges()
    expect(texto()).toContain('cambió de estado mientras lo mirabas')
    expect((vista.nativeElement as HTMLElement).querySelector('textarea')!.value).toBe('lo estoy mirando')
    expect(boton(/Tomar/)).toBeUndefined()
  })
})
