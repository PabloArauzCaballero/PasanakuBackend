import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { MedidasSinAviso } from './medidas-sin-aviso'

// Datos sintéticos: ningún dato real de personas.
const GW = 'http://gw/api/v1'
const URL = `${GW}/identidad/medidas-cuenta/sin-aviso`
const EXP = '44444444-4444-4444-8444-444444444444'
const MEDIDA = { expedienteId: EXP, cautelar: true, esperaDesde: '2026-01-10T12:00:00Z', dias: 3, situacion: 'CORREO_RECHAZADO' }

describe('CU-134 · Medidas sin aviso', () => {
  let http: HttpTestingController

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => http.verify())

  function montar() {
    const fixture = TestBed.createComponent(MedidasSinAviso)
    fixture.detectChanges()
    return { fixture, raiz: fixture.nativeElement as HTMLElement }
  }

  async function estabilizar(fixture: { whenStable: () => Promise<unknown>; detectChanges: () => void }) {
    await new Promise<void>((resolver) => setTimeout(resolver))
    await fixture.whenStable()
    fixture.detectChanges()
  }

  const pedido = () => http.expectOne((r) => r.url === URL)

  it('correcto: muestra cargando y después la medida, con qué falta y si la cuenta está frenada', async () => {
    const { fixture, raiz } = montar()
    expect(raiz.querySelector('ap-esqueleto')).toBeTruthy()
    pedido().flush({ medidas: [MEDIDA] })
    await estabilizar(fixture)
    expect(raiz.textContent).toContain('El correo fue rechazado')
    expect(raiz.textContent).toContain('hace 3 días')
    expect(raiz.textContent).toContain('Frenada mientras espera')
  })

  it('límite: sin medidas, el vacío orienta', async () => {
    const { fixture, raiz } = montar()
    pedido().flush({ medidas: [] })
    await estabilizar(fixture)
    expect(raiz.textContent).toContain('No hay medidas esperando aviso.')
  })

  it('inválido: un 500 es un error con reintento, sin el mensaje crudo ni un vacío', async () => {
    const { fixture, raiz } = montar()
    pedido().flush({ mensaje: 'NullPointerException' }, { status: 500, statusText: 'Error' })
    await estabilizar(fixture)
    expect(raiz.querySelector('ap-estado-de-error')).toBeTruthy()
    expect(raiz.textContent).not.toContain('NullPointerException')
    expect(raiz.textContent).not.toContain('No hay medidas esperando aviso.')
  })

  it('abre la ficha de la persona recién al pedirlo, leyendo el expediente', async () => {
    const { fixture, raiz } = montar()
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    pedido().flush({ medidas: [MEDIDA] })
    await estabilizar(fixture)
    const boton = [...raiz.querySelectorAll<HTMLButtonElement>('button')].find((b) => b.textContent?.includes('Abrir la ficha'))!
    boton.click()
    http.expectOne(`${GW}/identidad/medidas-cuenta/${EXP}`).flush({ usuarioId: 'u-1' })
    await estabilizar(fixture)
    expect(navegar).toHaveBeenCalledWith(['/cumplimiento/participantes', 'u-1'])
  })
})
