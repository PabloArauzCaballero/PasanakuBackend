import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY, GW } from '../../../nucleo/gateway'
import { PantallaColasMuertas } from './pantalla-colas-muertas'

/** Las respuestas de `auditoria` son un doble declarado (regla 65), con la forma del contrato. Datos sintéticos. */
const TOPICO = 'aportaya.aportes.periodo_recaudado'
const mensaje = (situacion = 'PENDIENTE') => ({ topico: TOPICO, particion: 0, posicion: 1, eventoId: 'ev-1', motivo: 'La base de datos falló o estaba ocupada.', cayo: '2026-12-27T10:00:00Z', reprocesos: 0, situacion })

describe('PantallaColasMuertas · CU-191', () => {
  let vista: ComponentFixture<PantallaColasMuertas>
  let http: HttpTestingController
  const raiz = () => vista.nativeElement as HTMLElement
  const texto = () => raiz().textContent ?? ''
  const boton = (nombre: RegExp) => [...raiz().querySelectorAll('button')].find((b) => nombre.test(b.textContent ?? ''))
  const listar = async (cuerpo: object) => {
    http.expectOne(`${GW}/plataforma/colas-muertas`).flush(cuerpo)
    await vista.whenStable()
  }
  const abrirYEscribir = async (motivo: string) => {
    await listar({ disponible: true, recortada: false, ultimosPorParticion: 100, mensajes: [mensaje()] })
    boton(/^\s*Reprocesar/)!.click()
    await vista.whenStable()
    const area = raiz().querySelector('textarea')!
    area.value = motivo
    area.dispatchEvent(new Event('input'))
    await vista.whenStable()
  }
  const confirmar = () => [...raiz().querySelectorAll('button')].filter((b) => b.textContent?.trim() === 'Reprocesar').at(-1)!

  beforeEach(async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
    vista = TestBed.createComponent(PantallaColasMuertas)
    vista.detectChanges()
    // Los envíos que no salieron se prueban en su propio archivo: aquí cada servicio contesta vacío.
    for (const p of http.match((r) => r.url.includes('/envios-fallidos/'))) p.flush({ envios: [], hayMas: false })
    await new Promise((r) => setTimeout(r))
  })
  afterEach(() => vista.destroy())

  it('«Volver a consultar» recarga también los envíos que no salieron', async () => {
    await listar({ disponible: true, recortada: false, ultimosPorParticion: 100, mensajes: [] })
    boton(/Volver a consultar/)!.click()
    await new Promise((r) => setTimeout(r))
    expect(http.match((r) => r.url.includes('/envios-fallidos/'))).toHaveLength(17)
    http.match(`${GW}/plataforma/colas-muertas`)
  })

  it('cargando: no dice que está vacía', () => {
    expect(texto()).not.toContain('No hay mensajes sin procesar')
    http.expectOne(`${GW}/plataforma/colas-muertas`)
  })

  it('con datos: cola, motivo en palabras y situación, sin violaciones de accesibilidad', async () => {
    await listar({ disponible: true, recortada: false, ultimosPorParticion: 100, mensajes: [mensaje(), mensaje('ESTACIONADO')].map((m, i) => ({ ...m, posicion: i })) })
    for (const t of [TOPICO, 'La base de datos falló', 'Pendiente', 'Apartado', 'Se revisa a mano']) expect(texto()).toContain(t)
    expect((await axe(vista.nativeElement)).violations).toEqual([])
    expect(texto()).not.toContain('No se revisó toda la cola')
  })

  it('si la lectura se recortó lo dice, y no lo dice cuando entró todo', async () => {
    await listar({ disponible: true, recortada: true, ultimosPorParticion: 100, mensajes: [mensaje()] })
    expect(texto()).toContain('los últimos 100 registros')
  })

  it('recortada y sin nada para mostrar: no afirma que no hay pendientes', async () => {
    await listar({ disponible: true, recortada: true, ultimosPorParticion: 100, mensajes: [] })
    expect(texto()).toContain('No hay pendientes en lo que se revisó')
    expect(texto()).not.toContain('No hay mensajes sin procesar')
  })

  it('vacía', async () => {
    await listar({ disponible: true, recortada: false, ultimosPorParticion: 100, mensajes: [] })
    expect(texto()).toContain('No hay mensajes sin procesar')
  })

  it('la cola no responde: no se lee como vacía', async () => {
    await listar({ disponible: false, recortada: false, ultimosPorParticion: 0, mensajes: [] })
    expect(texto()).toContain('No es lo mismo que')
    expect(texto()).not.toContain('No hay mensajes sin procesar')
  })

  it('error: se puede reintentar', async () => {
    http.expectOne(`${GW}/plataforma/colas-muertas`).flush({}, { status: 500, statusText: 'x' })
    await vista.whenStable()
    expect(boton(/Volver a intentar/)).toBeDefined()
  })

  it('pide motivo antes de reprocesar, lo manda una vez y dice qué pasó', async () => {
    await abrirYEscribir('corto')
    confirmar().click()
    http.expectNone((r) => r.method === 'POST')
    const area = raiz().querySelector('textarea')!
    area.value = 'se corrigió el permiso'
    area.dispatchEvent(new Event('input'))
    await vista.whenStable()
    confirmar().click()
    confirmar().click()
    const envio = http.expectOne(`${GW}/plataforma/colas-muertas/${TOPICO}/reprocesos`)
    expect(envio.request.body).toEqual({ motivo: 'se corrigió el permiso' })
    envio.flush({ republicados: 1, estacionados: 0 })
    await new Promise((r) => setTimeout(r))
    await listar({ disponible: true, recortada: false, ultimosPorParticion: 100, mensajes: [] })
    expect(texto()).toContain('Se volvieron a entregar 1')
  })

  it('sin permiso: lo dice y conserva lo escrito', async () => {
    await abrirYEscribir('se corrigió el permiso')
    confirmar().click()
    http.expectOne((r) => r.method === 'POST').flush({}, { status: 403, statusText: 'x' })
    await new Promise((r) => setTimeout(r))
    await vista.whenStable()
    expect(texto()).toContain('no reprocesar')
    expect(raiz().querySelector('textarea')!.value).toBe('se corrigió el permiso')
  })
})
