import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { FormularioDeclararIncidente } from './formulario-declarar-incidente'

const GW = 'https://gw.test'
type Form = { titulo: { set(v: string): void }; severidad: { set(v: string): void }; sistema: { set(v: string): void }; descripcion: { set(v: string): void }; titulo$?: never; declarar(): Promise<void>; enviando(): boolean; abierto(): boolean; rechazo(): { mensaje: string } | null }

function montar() {
  TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
  const fixture = TestBed.createComponent(FormularioDeclararIncidente)
  fixture.componentRef.setInput('abierto', true)
  fixture.detectChanges()
  return { fixture, f: fixture.componentInstance as unknown as Form, http: TestBed.inject(HttpTestingController) }
}

function completar(f: Form) {
  f.titulo.set('Cobros lentos en aportes')
  f.severidad.set('SEV2')
  f.sistema.set('aportes')
  f.descripcion.set('Latencia alta desde las 10:00 (sintetico)')
}

describe('FormularioDeclararIncidente (CU-159)', () => {
  it('inválido: incompleto no envía nada y señala cada campo con su mensaje', async () => {
    const { fixture, f, http } = montar()
    await f.declarar()
    fixture.detectChanges()
    http.expectNone(`${GW}/plataforma/incidentes`)
    const texto = (fixture.nativeElement as HTMLElement).textContent ?? ''
    expect(texto).toContain('Escribí un título de 5 a 160 caracteres.')
    expect(texto).toContain('Describí el incidente en al menos 10 caracteres.')
  })

  it('correcto: completo envía una sola vez aunque se pulse dos veces, y se cierra al declarar', async () => {
    const { f, http } = montar()
    completar(f)
    const primero = f.declarar()
    const segundo = f.declarar()
    expect(f.enviando()).toBe(true)
    const req = http.expectOne(`${GW}/plataforma/incidentes`)
    expect(req.request.body).toMatchObject({ titulo: 'Cobros lentos en aportes', severidad: 'SEV2', impactoUsuarios: 0 })
    req.flush({ id: 'i-1', estado: 'DETECTADO' })
    await Promise.all([primero, segundo])
    expect(f.abierto()).toBe(false)
  })

  it('límite: un 403 deja lo escrito, desbloquea el botón y dice que no hay acceso (nunca el error crudo)', async () => {
    const { fixture, f, http } = montar()
    completar(f)
    const envio = f.declarar()
    http.expectOne(`${GW}/plataforma/incidentes`).flush({ codigo: 'AP-AUTH-403', mensaje: 'stack interno', trazaId: 't-9' }, { status: 403, statusText: 'Forbidden' })
    await envio
    fixture.detectChanges()
    expect(f.enviando()).toBe(false)
    expect(f.abierto()).toBe(true)
    expect(f.rechazo()?.mensaje).toBe('No tenés acceso a esto.')
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('stack interno')
  })
})
